package dev.kobbler.app.ui.player

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.platform.Settings
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.kobfocus.FocusScopeHost
import dev.kobbler.kobfocus.FocusScopeStore
import dev.kobbler.kobplayer.PlayerState
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertEquals

/** Going home must leave the title playing: a pause takes picture-in-picture away with it. */
@OptIn(ExperimentalTestApi::class)
class SwipeIsNoTapTest {

    private class Touch(val name: String, val act: TouchInjectionScope.() -> Unit)

    private fun TouchInjectionScope.drag(from: Offset, by: Offset, release: TouchInjectionScope.() -> Unit) {
        down(from)
        repeat(6) { moveBy(by / 6f) }
        release()
    }

    private val swipes = listOf(
        Touch("home swipe from the bottom edge") { drag(Offset(centerX, height - 4f), Offset(0f, -200f)) { up() } },
        Touch("home swipe begun above the edge") { drag(Offset(centerX, height - 60f), Offset(0f, -200f)) { up() } },
        Touch("home swipe the system took over") { drag(Offset(centerX, height - 4f), Offset(0f, -200f)) { cancel() } },
        Touch("flick with no move between press and release") { down(Offset(centerX, height - 4f)); updatePointerBy(0, Offset(0f, -120f)); up() },
        Touch("short drag up the middle") { drag(center, Offset(0f, -30f)) { up() } },
        Touch("drag that comes back to where it began") {
            down(center)
            repeat(4) { moveBy(Offset(0f, -20f)) }
            repeat(4) { moveBy(Offset(0f, 20f)) }
            up()
        },
        Touch("shade swipe from the top") { drag(Offset(centerX, 4f), Offset(0f, 150f)) { up() } },
        Touch("back swipe from the left") { drag(Offset(4f, centerY), Offset(400f, 0f)) { up() } },
        Touch("press on the picture the system took over") { down(center); cancel() },
        Touch("tap on the bottom edge") { click(Offset(centerX, height - 4f)) },
        Touch("scrub the system took over") { drag(center, Offset(200f, -20f)) { cancel() } },
        Touch("two home swipes") { repeat(2) { drag(Offset(centerX, height - 4f), Offset(0f, -200f)) { up() }; advanceEventTime(80) } },
        Touch("two swipes up the right side from the edge") { repeat(2) { drag(Offset(width * 0.9f, height - 4f), Offset(0f, -200f)) { up() }; advanceEventTime(80) } },
    )

    private fun playing(playingState: PlayerState = PlayerState.PLAYING, check: DesktopComposeUiTest.(FakePlayer) -> Unit) {
        val stored = Settings.getString(KEY_PICTURE_IN_PICTURE)
        Settings.remove(KEY_PICTURE_IN_PICTURE)
        try {
            runUiTest(width = 844, height = 390) {
                val player = FakePlayer().apply {
                    durationMs.value = 1_800_000
                    currentMs.value = 600_000
                    positionReported.value = true
                    isPlaying.value = playingState == PlayerState.PLAYING
                    state.value = playingState
                }
                val state = GlobalPlayerState().apply {
                    mediaType = "episode"; mediaId = "ep-1"; sessionId = "s"; title = "The Twin"; isFullscreen = true
                }
                setContent {
                    FocusScopeHost(id = "test", store = FocusScopeStore()) {
                        KobappTheme(formFactor = FormFactor.Phone) {
                            PersistentVideoSurface(
                                player = player, state = state, api = KobblerApi(HttpClient(), "http://127.0.0.1:1", "token"),
                                formFactor = FormFactor.Phone, onToggleFullscreen = null, isFullscreen = true,
                                scope = CoroutineScope(Dispatchers.Unconfined), videoSurface = { },
                            )
                        }
                    }
                }
                settle()
                check(player)
            }
        } finally {
            if (stored != null) Settings.putString(KEY_PICTURE_IN_PICTURE, stored)
        }
    }

    private fun DesktopComposeUiTest.settle() {
        mainClock.advanceTimeBy(600)
        waitForIdle()
    }

    @Test
    fun `no swipe over the picture pauses, seeks or takes picture-in-picture away`() {
        val wrong = mutableListOf<String>()
        for (swipe in swipes) for (controls in listOf(false, true)) playing { player ->
            if (controls) revealControls(FormFactor.Phone)
            player.calls.clear()
            onRoot().performTouchInput { swipe.act(this) }
            settle()
            val did = player.calls.filter { it == "pause" || it == "play" || it.startsWith("seek") }
            if (did.isNotEmpty() || !PictureInPicture.armed.value) wrong += "${swipe.name}, controls ${if (controls) "up" else "hidden"}: $did, armed ${PictureInPicture.armed.value}"
        }
        assertEquals(emptyList(), wrong)
    }

    @Test
    fun `a swipe that starts on the play button does not press it`() = playing { player ->
        revealControls(FormFactor.Phone)
        onNodeWithContentDescription("Play/Pause").performTouchInput { drag(Offset(centerX, height - 4f), Offset(0f, -height * 0.7f)) { up() } }
        settle()
        assertEquals(true, player.isPlaying.value)
        onNodeWithContentDescription("Play/Pause").performTouchInput { down(center); moveBy(Offset(3f, 2f)); up() }
        settle()
        assertEquals(false, player.isPlaying.value, "a finger that rolls a little still presses")
    }

    @Test
    fun `a drag across the picture seeks when it is let go, not when the system takes it`() {
        fun seeks(release: TouchInjectionScope.() -> Unit): Int {
            var seeks = 0
            playing { player ->
                onRoot().performTouchInput { drag(center, Offset(200f, -20f), release) }
                settle()
                seeks = player.seeks().size
            }
            return seeks
        }
        assertEquals(1, seeks { up() })
        assertEquals(0, seeks { cancel() })
    }

    @Test
    fun `a tap in the middle still pauses, however much it trembles`() = playing { player ->
        onRoot().performTouchInput { down(center); moveBy(Offset(3f, 2f)); up() }
        settle()
        assertEquals(false, player.isPlaying.value)
    }

    @Test
    fun `home while a title refills its buffer still shrinks it`() = playing { player ->
        player.isPlaying.value = false
        player.state.value = PlayerState.BUFFERING
        settle()
        assertEquals(true, PictureInPicture.armed.value)
        player.state.value = PlayerState.PAUSED
        settle()
        assertEquals(false, PictureInPicture.armed.value)
    }
}
