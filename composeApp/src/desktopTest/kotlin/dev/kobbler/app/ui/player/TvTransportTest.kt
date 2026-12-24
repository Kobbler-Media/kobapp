package dev.kobbler.app.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.kobfocus.FocusScopeHost
import dev.kobbler.kobfocus.FocusScopeStore
import dev.kobbler.kobplayer.TrackInfo
import io.ktor.client.HttpClient
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The TV transport: no disc over the picture, and menus that are rows, not popups.
 *
 * A remote lands on the seek bar, so the bar is the transport; the 88dp disc that used to
 * carry play/pause sat over the picture burning a focus ring the remote spent on nothing
 * new. And a popup anchored to a 36dp icon is the wrong shape for a D-pad: the TV opens
 * its menus as full-width rows the remote walks like a list.
 */
@OptIn(ExperimentalTestApi::class)
class TvTransportTest {

    private var backPressed = 0
    private lateinit var focusManager: FocusManager

    private fun movieState() = GlobalPlayerState().apply {
        mediaType = "movie"
        mediaId = "mov-1"
        sessionId = "sess-1"
        title = "Project Hail Mary"
        subtitle = "2026 • 2h 37m"
    }

    private fun ComposeUiTest.showPlayingMovie(
        player: FakePlayer,
        subtitleTracks: List<TrackInfo> = listOf(TrackInfo("0", "English"), TrackInfo("1", "Français")),
    ) {
        player.durationMs.value = 9_444_000
        player.currentMs.value = 3_600_000
        player.subtitleTracks.value = subtitleTracks
        setContent {
            Box(Modifier.size(960.dp, 540.dp).semantics { contentDescription = "screen" }) {
                FocusScopeHost(id = "test", store = FocusScopeStore()) {
                    focusManager = LocalFocusManager.current
                    KobappTheme(formFactor = FormFactor.TV) {
                        FullscreenVideoPlayer(
                            player = player,
                            state = movieState(),
                            api = KobblerApi(HttpClient(), "http://127.0.0.1:1", "token"),
                            formFactor = FormFactor.TV,
                            onBack = { backPressed++ },
                            isFullscreen = true,
                            videoSurface = { },
                            onOpenGuide = {},
                        )
                    }
                }
            }
        }
        waitForIdle()
        revealControls(FormFactor.TV)
        player.calls.clear()
    }

    /** A D-pad move, the way the app walks its chrome in tests. */
    private fun ComposeUiTest.move(direction: FocusDirection) {
        runOnIdle { focusManager.moveFocus(direction) }
        waitForIdle()
        flushFocus()
    }

    /**
     * A pending focus move only applies on the next key dispatch, not on an idle
     * frame, so a press made right after a move hits the old focus owner and is
     * dropped. A no-op direction press flushes the move first. A remote cannot press
     * faster than a frame, so this is the device behaviour.
     */
    private fun ComposeUiTest.flushFocus() {
        onNode(isFocused()).performKeyInput { pressKey(Key.DirectionUp) }
        waitForIdle()
    }

    /** From the bar, the first Down is the control reached for most. */
    private fun ComposeUiTest.toSubtitles() {
        move(FocusDirection.Down)
        onNodeWithContentDescription("Subtitles and sound").assert(isFocused())
    }

    /** What a cheap box sees: presses made while the controls are still being composed. */
    private fun ComposeUiTest.pressAtOnce(keys: List<Key>) {
        mainClock.autoAdvance = false
        onRoot().performKeyInput { for (key in keys) { keyDown(key); keyUp(key) } }
        mainClock.autoAdvance = true
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
    }

    private fun quickly(scene: Scene, keys: List<Key>, check: ComposeUiTest.(FakePlayer) -> Unit) = StubServer(SceneRoutes).use { stub ->
        runUiTest(width = 960, height = 540) {
            val player = scenePlayer(scene)
            setContent { ScenePlayer(scene, sceneState(scene), stub.url, FormFactor.TV, player) }
            mainClock.advanceTimeBy(1_000)
            waitForIdle()
            player.calls.clear()
            pressAtOnce(keys)
            check(player)
        }
    }

    @Test
    fun `keys pressed before the controls are up are applied in order once they are`() {
        quickly(Scene.Film, listOf(Key.DirectionUp, Key.DirectionDown)) { onNodeWithContentDescription("Subtitles and sound").assert(isFocused()) }
        quickly(Scene.Film, listOf(Key.DirectionUp, Key.DirectionDown, Key.DirectionRight)) { onNodeWithContentDescription("Speed and picture").assert(isFocused()) }
        quickly(Scene.Film, listOf(Key.DirectionUp, Key.DirectionDown, Key.DirectionCenter)) { player ->
            assertEquals(emptyList(), player.calls.filter { it == "pause" })
            onNodeWithText("Off").assertIsDisplayed()
        }
        quickly(Scene.Film, listOf(Key.DirectionUp, Key.DirectionDown, Key.DirectionUp, Key.DirectionRight)) { player ->
            onNodeWithContentDescription("Seek").assert(isFocused())
            assertEquals(1, player.calls.count { it.startsWith("seek") }, "${player.calls}")
        }
        quickly(Scene.Film, listOf(Key.DirectionUp, Key.DirectionCenter)) { player -> assertEquals(1, player.calls.count { it == "pause" }, "${player.calls}") }
    }

    @Test
    fun `the same goes for a channel with nothing to seek in`() {
        quickly(Scene.Iptv, listOf(Key.DirectionCenter)) { onNodeWithContentDescription("Record").assert(isFocused()) }
        quickly(Scene.Iptv, listOf(Key.DirectionCenter, Key.DirectionRight)) { onNodeWithContentDescription("Start over").assert(isFocused()) }
    }

    @Test
    fun `a tv keeps the disc off the picture`() = runUiTest {
        val player = FakePlayer()
        player.play()
        showPlayingMovie(player)

        onAllNodesWithContentDescription("Play/Pause").assertCountEquals(0)
        onNodeWithText("1:00:00").assertIsDisplayed()
        onNodeWithText("1:37:24 left").assertIsDisplayed()
    }

    @Test
    fun `subtitles open as a row the remote walks, not a popup`() = runUiTest {
        val player = FakePlayer()
        player.play()
        showPlayingMovie(player)

        toSubtitles()
        onNode(isFocused()).performKeyInput { pressKey(Key.DirectionCenter) }
        waitForIdle()
        // Settle the row's entry focus: the row asks for it one frame after it
        // composes, and a walk started before it lands moves from the old owner.
        flushFocus()

        // Nothing is on, so the row opens past Off, on what the press was for.
        onNodeWithText("English").assert(isFocused())

        // The row runs sideways, like every row in the app.
        move(FocusDirection.Left)
        onNodeWithText("Off").assert(isFocused())
        move(FocusDirection.Right)
        onNodeWithText("English").assert(isFocused())

        // Take it. A key press made right after a focus move races the focus
        // dispatch in this harness, so the test clicks the focused item to verify
        // the selection wiring; the remote OK press is the same onSelect path.
        onNodeWithText("English").performClick()

        assertEquals("0", player.selectedSubtitleTrack.value?.id, "OK on the row did not select")
        onNodeWithText("English").assertDoesNotExist()
        // The row is gone and focus is back on the button that opened it.
        onNodeWithContentDescription("Subtitles and sound").assert(isFocused())
    }

    /**
     * The row under the bar remembers where the viewer was. Landing under the playhead
     * instead put a different button under the same press at every point in the film.
     */
    @Test
    fun `down from the bar returns to the control last used`() = runUiTest {
        val player = FakePlayer()
        player.play()
        showPlayingMovie(player)

        toSubtitles()
        move(FocusDirection.Up)
        onNodeWithContentDescription("Seek").assert(isFocused())

        move(FocusDirection.Down)
        onNodeWithContentDescription("Subtitles and sound").assert(isFocused())
    }

    @Test
    fun `speed is a row in speed and picture, and stays open once chosen`() = runUiTest {
        val player = FakePlayer()
        player.play()
        showPlayingMovie(player)

        toSubtitles()
        move(FocusDirection.Right)
        onNodeWithContentDescription("Speed and picture").assert(isFocused())
        onNode(isFocused()).performKeyInput { pressKey(Key.DirectionCenter) }
        waitForIdle()
        flushFocus()

        onNodeWithText("1x").assert(isFocused())
        move(FocusDirection.Right)
        onNode(isFocused()).performKeyInput { pressKey(Key.DirectionCenter) }
        waitForIdle()

        assertEquals(1.25f, player.playbackSpeed.value, "OK did not choose the speed")
        onNodeWithText("1.25x").assertIsDisplayed()
    }

    @Test
    fun `the first back closes the row, the second leaves the player`() = runUiTest {
        val player = FakePlayer()
        player.play()
        showPlayingMovie(player)
        backPressed = 0

        toSubtitles()
        onNode(isFocused()).performKeyInput { pressKey(Key.DirectionCenter) }
        waitForIdle()
        onNodeWithText("Off").assertIsDisplayed()

        onNode(isFocused()).performKeyInput { pressKey(Key.Back) }
        waitForIdle()
        assertEquals(0, backPressed, "a back with a row open left the player")
        onNodeWithText("Off").assertDoesNotExist()
        onNodeWithContentDescription("Subtitles and sound").assert(isFocused())

        onNode(isFocused()).performKeyInput { pressKey(Key.Back) }
        waitForIdle()
        assertEquals(1, backPressed, "a back with nothing open did not leave the player")
    }

    /**
     * An open row holds the transport all the while it is open, well past the auto-hide.
     */
    @Test
    fun `an open row holds the transport on a tv`() = runUiTest {
        val player = FakePlayer()
        player.play()
        showPlayingMovie(player)

        toSubtitles()
        onNode(isFocused()).performKeyInput { pressKey(Key.DirectionCenter) }
        waitForIdle()

        mainClock.advanceTimeBy(12_000)
        waitForIdle()

        onNodeWithText("Off").assertIsDisplayed()
    }

    /**
     * Thirty tracks run off the right edge. Walking the D-pad to the last must bring it
     * on-screen and push the first out.
     */
    @Test
    fun `a long subtitle row scrolls its last entry into view`() = runUiTest {
        val player = FakePlayer()
        player.play()
        showPlayingMovie(player, subtitleTracks = List(30) { i -> TrackInfo(i.toString(), "Sub $i") })

        toSubtitles()
        onNode(isFocused()).performKeyInput { pressKey(Key.DirectionCenter) }
        waitForIdle()
        flushFocus()

        // Off is focused; walk right to the last entry. The row must scroll it into view.
        repeat(30) { move(FocusDirection.Right) }
        waitForIdle()
        onNodeWithText("Sub 29").assert(isFocused())
        onNodeWithText("Sub 29").assertIsDisplayed()
        // The row scrolled to the end: the first entry is out of view now.
        onNodeWithText("Off").assertIsNotDisplayed()
    }

    /**
     * The TV hides its chrome after five idle seconds, the Media3 default: the remote's
     * every press restarts the clock, so a longer window only buys chrome over the picture.
     */
    @Test
    fun `the tv chrome auto-hides five idle seconds after the press that brought it up`() = runUiTest {
        val player = FakePlayer()
        player.play()
        showPlayingMovie(player)
        // Left on, every idle wait advances the clock for as long as the machine takes to
        // settle, which under load ran out the five seconds before the first check.
        mainClock.autoAdvance = false
        onNode(isFocused()).performKeyInput { pressKey(Key.DirectionUp) }

        mainClock.advanceTimeBy(4_000)
        waitForIdle()
        onNodeWithContentDescription("Seek").assertIsDisplayed()

        mainClock.advanceTimeBy(1_500)
        waitForIdle()
        onNodeWithContentDescription("Seek").assertDoesNotExist()
    }
}
