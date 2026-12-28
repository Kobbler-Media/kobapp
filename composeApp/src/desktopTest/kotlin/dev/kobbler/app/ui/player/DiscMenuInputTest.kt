package dev.kobbler.app.ui.player

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.platform.Settings
import dev.kobbler.app.runUiTest
import dev.kobbler.kobplayer.AspectRatio
import dev.kobbler.kobplayer.DiscMenu
import dev.kobbler.kobplayer.DiscStart
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Who gets the keys and the pointer while a disc plays with its own menus; the rules are DiscControls'. */
@OptIn(ExperimentalTestApi::class)
class DiscMenuInputTest {

    private val arrowsAndOk = listOf(Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight, Key.Enter)
    private val asDiscKeys = listOf("disc:Up", "disc:Down", "disc:Left", "disc:Right", "disc:Select")
    private val everywhere = listOf(FormFactor.TV, FormFactor.Desktop, FormFactor.Phone)

    private fun playing(formFactor: FormFactor, menu: DiscMenu, lengthMs: Long = 3_240_000, film: Boolean = false, topMenu: Boolean = true, settleMs: Long = 6_000, onBack: () -> Unit = {}, check: ComposeUiTest.(FakePlayer) -> Unit) =
        StubServer(SceneRoutes).use { stub ->
            runUiTest(width = 960, height = 600) {
                val player = scenePlayer(Scene.Film).apply {
                    discMenu.value = menu
                    discTopMenu.value = topMenu
                    durationMs.value = lengthMs
                    videoSize.value = 1920 to 1080
                }
                val state = sceneState(Scene.Film).apply {
                    discStart = DiscStart.Menus
                    discPlaysFilm = film
                    skipSegments = emptyList()
                }
                setContent { ScenePlayer(Scene.Film, state, stub.url, formFactor, player, onBack = onBack) }
                mainClock.advanceTimeBy(settleMs)
                waitForIdle()
                player.calls.clear()
                check(player)
            }
        }

    private fun ComposeUiTest.press(keys: List<Key>) {
        // A button's label under the mouse is a root of its own.
        onAllNodes(isRoot()).onFirst().performKeyInput { keys.forEach { pressKey(it) } }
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
        onNodeWithContentDescription("Pop-up menu").assertIsDisplayed()
        onAllNodesWithText("left", substring = true).assertCountEquals(0)
        player.calls.clear()
        press(listOf(Key.DirectionLeft))
        assertEquals(emptyList(), player.discCalls())
    }

    @Test
    fun `the controls stay off a menu that paused its film, and come up for any other pause`() = everywhere.forEach { formFactor ->
        for (byDisc in listOf(true, false)) playing(formFactor, DiscMenu.Showing, film = true) { player ->
            player.discPaused.value = byDisc
            player.pause()
            waitForIdle()
            onAllNodesWithContentDescription("Subtitles and sound").assertCountEquals(if (byDisc) 0 else 1)
            player.calls.clear()
            if (byDisc) press(listOf(Key.Enter))
            assertEquals(if (byDisc) listOf("disc:Select") else emptyList(), player.discCalls(), "$formFactor")
            player.discMenu.value = DiscMenu.Hidden
            waitForIdle()
            onAllNodesWithContentDescription("Subtitles and sound").assertCountEquals(1)
        }
    }

    private fun leavingWith(formFactor: FormFactor, menu: DiscMenu, film: Boolean = false, check: ComposeUiTest.(FakePlayer, left: () -> Int) -> Unit) {
        var left = 0
        playing(formFactor, menu, film = film, onBack = { left++ }) { player -> check(player) { left } }
    }

    private fun ComposeUiTest.pressAfterAWhile(key: Key) {
        mainClock.advanceTimeBy(2_000)
        press(listOf(key))
    }

    @Test
    fun `back closes what was opened on a menu, and the next one leaves whatever the disc made of it`() = everywhere.forEach { formFactor ->
        leavingWith(formFactor, DiscMenu.Showing) { player, left ->
            press(listOf(Key.Enter, Key.DirectionDown))
            player.calls.clear()
            press(listOf(Key.Escape))
            assertEquals(listOf("disc:PopupMenu"), player.discCalls(), "$formFactor")
            assertEquals(0, left(), "$formFactor")
            pressAfterAWhile(Key.Escape)
            assertEquals(1, left(), "$formFactor")
        }
    }

    @Test
    fun `back leaves a menu on which nothing was opened`() = everywhere.forEach { formFactor ->
        leavingWith(formFactor, DiscMenu.Showing) { player, left ->
            press(listOf(Key.DirectionRight, Key.Escape))
            assertEquals(listOf("disc:Right"), player.discCalls(), "$formFactor")
            assertEquals(1, left(), "$formFactor")
        }
    }

    @Test
    fun `back leaves once the disc has moved on from the menu`() = leavingWith(FormFactor.TV, DiscMenu.Showing) { player, left ->
        press(listOf(Key.Enter))
        player.discMenu.value = DiscMenu.Hidden
        waitForIdle()
        press(listOf(Key.Escape))
        assertEquals(listOf("disc:Select"), player.discCalls())
        assertEquals(1, left())
    }

    @Test
    fun `a page opened by a tap or a click is closed by back too`() = listOf(FormFactor.Phone, FormFactor.Desktop).forEach { formFactor ->
        leavingWith(formFactor, DiscMenu.Showing) { player, left ->
            if (formFactor == FormFactor.Phone) onRoot().performTouchInput { click(Offset(240f, 300f)) }
            else onRoot().performMouseInput { click(Offset(240f, 300f)) }
            waitForIdle()
            press(listOf(Key.Escape))
            assertEquals(listOf("disc:PopupMenu"), player.discCalls(), "$formFactor")
            pressAfterAWhile(Key.Escape)
            assertEquals(1, left(), "$formFactor")
        }
    }

    // Android 16 sends one press both as a key and as a back gesture.
    @Test
    fun `one back press that arrives twice closes a popup and no more`() = listOf(false, true).forEach { closesFirst ->
        leavingWith(FormFactor.TV, DiscMenu.Showing, film = true) { player, left ->
            press(listOf(Key.Escape))
            if (closesFirst) player.discMenu.value = DiscMenu.Hidden
            press(listOf(Key.Escape))
            assertEquals(listOf("disc:PopupMenu"), player.discCalls())
            assertEquals(0, left())
            pressAfterAWhile(Key.Escape)
            assertEquals(1, left())
        }
    }

    @Test
    fun `a menu the disc will not open here is said to be missing`() = listOf(
        Key.D to "This disc has no pop-up menu here",
        Key.T to "This disc doesn't open its menu here",
    ).forEach { (key, words) ->
        for (opens in listOf(false, true)) playing(FormFactor.TV, DiscMenu.Hidden, film = true) { player ->
            press(listOf(key))
            if (opens) player.discMenu.value = DiscMenu.Showing
            mainClock.autoAdvance = false
            mainClock.advanceTimeBy(4_500)
            onAllNodesWithText(words).assertCountEquals(if (opens) 0 else 1)
        }
    }

    @Test
    fun `going to the disc's menu is offered only where the disc allows it and it is not up`() {
        fun offered(menu: DiscMenu, film: Boolean, topMenu: Boolean, count: Int) = playing(FormFactor.TV, menu, film = film, topMenu = topMenu) { player ->
            press(listOf(Key.K))
            onNodeWithContentDescription("Pop-up menu").assertIsDisplayed()
            onAllNodesWithContentDescription("Disc menu").assertCountEquals(count)
            player.discTopMenu.value = !topMenu
            waitForIdle()
            if (menu == DiscMenu.Hidden) onAllNodesWithContentDescription("Disc menu").assertCountEquals(1 - count)
        }
        offered(DiscMenu.Hidden, film = true, topMenu = true, count = 1)
        offered(DiscMenu.Hidden, film = true, topMenu = false, count = 0)
        offered(DiscMenu.Showing, film = true, topMenu = true, count = 1)
        offered(DiscMenu.Showing, film = false, topMenu = true, count = 0)
    }

    @Test
    fun `a forbidden menu is refused at once and never asked for`() = playing(FormFactor.TV, DiscMenu.Hidden, film = true, topMenu = false) { player ->
        press(listOf(Key.T))
        onAllNodesWithText("This disc doesn't open its menu here").assertCountEquals(1)
        assertEquals(emptyList(), player.discCalls())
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
    fun `the hint about drags goes away though a menu comes up over it`() {
        val hint = "Drag up or down on either side"
        val count = "player.gesture_hint_count"
        val before = Settings.getString(count)
        Settings.putString(count, "0")
        try {
            playing(FormFactor.Phone, DiscMenu.Hidden, settleMs = 500) { player ->
                onAllNodesWithText(hint).assertCountEquals(1)
                player.discMenu.value = DiscMenu.Showing
                mainClock.advanceTimeBy(5_000)
                player.discMenu.value = DiscMenu.Hidden
                mainClock.advanceTimeBy(5_000)
                waitForIdle()
                onAllNodesWithText(hint).assertCountEquals(0)
            }
        } finally {
            Settings.putString(count, before ?: "0")
        }
    }

    @Test
    fun `a phone has a remote on screen over a menu, and none over the film`() {
        playing(FormFactor.Phone, DiscMenu.Showing) { player ->
            listOf("Up", "Down", "Left", "Right", "OK", "Pop-up menu").forEach { onNodeWithContentDescription(it).performClick() }
            waitForIdle()
            assertEquals(asDiscKeys + "disc:PopupMenu", player.discCalls())
            assertEquals(emptyList(), player.calls.filter { it.startsWith("point") }, "a press on the remote is not a tap on the menu")
        }
        playing(FormFactor.Phone, DiscMenu.Hidden) { onAllNodesWithContentDescription("OK").assertCountEquals(0) }
        listOf(FormFactor.Desktop, FormFactor.TV).forEach { formFactor ->
            playing(formFactor, DiscMenu.Showing) { onAllNodesWithContentDescription("OK").assertCountEquals(0) }
        }
    }

    @Test
    fun `the remote on screen can be put away and brought back`() = playing(FormFactor.Phone, DiscMenu.Showing) {
        onNodeWithContentDescription("Hide remote").performClick()
        waitForIdle()
        onAllNodesWithContentDescription("OK").assertCountEquals(0)
        onRoot().performTouchInput { click(Offset(240f, 300f)) }
        waitForIdle()
        onNodeWithContentDescription("Show remote").performClick()
        waitForIdle()
        onNodeWithContentDescription("OK").assertIsDisplayed()
    }

    @Test
    fun `the remote can be dragged off what it covers, but not off the screen`() = playing(FormFactor.Phone, DiscMenu.Showing) { player ->
        val before = onNodeWithContentDescription("OK").getUnclippedBoundsInRoot()
        onNodeWithContentDescription("OK").performTouchInput { swipe(center, center + Offset(-300f, -100f)) }
        waitForIdle()
        val after = onNodeWithContentDescription("OK").getUnclippedBoundsInRoot()
        assertTrue(after.left < before.left - 200.dp && after.top < before.top - 50.dp, "$before to $after")
        assertEquals(emptyList(), player.discCalls(), "a drag presses nothing")
        onNodeWithContentDescription("OK").performTouchInput { swipe(center, center + Offset(-3_000f, 0f)) }
        waitForIdle()
        assertTrue(onNodeWithContentDescription("Left").getUnclippedBoundsInRoot().left >= 0.dp)
    }

    @Test
    fun `a press between the remote's keys goes to the nearest one and not to the menu`() = playing(FormFactor.Phone, DiscMenu.Showing) { player ->
        val ok = onNodeWithContentDescription("OK").getUnclippedBoundsInRoot()
        val (x, y) = (ok.left + ok.right) / 2 to (ok.top + ok.bottom) / 2
        for ((dx, dy) in listOf(-38 to -32, -32 to -38, 38 to 32, 32 to 38)) {
            onRoot().performTouchInput { click(Offset((x + dx.dp).toPx(), (y + dy.dp).toPx())) }
            waitForIdle()
        }
        assertEquals(listOf("disc:Left", "disc:Up", "disc:Right", "disc:Down"), player.discCalls())
        assertEquals(emptyList(), player.calls.filter { it.startsWith("point") })
    }

    @Test
    fun `the remote stays where it was dragged when the next menu comes up`() = playing(FormFactor.Phone, DiscMenu.Showing) { player ->
        onNodeWithContentDescription("OK").performTouchInput { swipe(center, center + Offset(-300f, -100f)) }
        waitForIdle()
        val dragged = onNodeWithContentDescription("OK").getUnclippedBoundsInRoot()
        player.discMenu.value = DiscMenu.Hidden
        waitForIdle()
        onAllNodesWithContentDescription("OK").assertCountEquals(0)
        player.discMenu.value = DiscMenu.Showing
        waitForIdle()
        assertEquals(dragged, onNodeWithContentDescription("OK").getUnclippedBoundsInRoot())
    }

    @Test
    fun `a tap falls on the whole menu whatever shape was picked for the film`() = AspectRatio.entries.forEach { shape ->
        playing(FormFactor.Phone, DiscMenu.Showing) { player ->
            player.aspectRatio.value = shape
            waitForIdle()
            onRoot().performTouchInput { click(Offset(240f, 435f)) }
            waitForIdle()
            assertEquals(listOf("point:0.25,0.75:press"), player.calls.filter { it.startsWith("point") }, "$shape")
        }
    }

    @Test
    fun `the mouse moves the highlight and a click selects`() = playing(FormFactor.Desktop, DiscMenu.Showing) { player ->
        onRoot().performMouseInput { moveTo(Offset(480f, 300f)) }
        waitForIdle()
        assertEquals("point:0.50,0.50", player.calls.last { it.startsWith("point") })
        onRoot().performMouseInput { click(Offset(720f, 165f)) }
        waitForIdle()
        assertEquals(listOf("point:0.75,0.25:press"), player.calls.filter { it.endsWith(":press") })
        assertEquals(emptyList(), player.discCalls())
    }

    @Test
    fun `a tap over the film is the player's`() = playing(FormFactor.Phone, DiscMenu.Hidden) { player ->
        onAllNodesWithContentDescription("Disc menu").assertCountEquals(0)
        onRoot().performTouchInput { click(Offset(480f, 300f)) }
        mainClock.advanceTimeBy(500)
        waitForIdle()
        onNodeWithContentDescription("Disc menu").assertIsDisplayed()
        assertEquals(emptyList(), player.calls.filter { it.startsWith("point") })
    }
}
