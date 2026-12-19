package dev.kobbler.app.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.platform.FormFactor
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

/**
 * A headset's double tap, the notification and the lock screen pause through the media
 * session, not the bar: the picture stopped with nothing on it to say so or to resume from.
 */
@OptIn(ExperimentalTestApi::class)
class OutsidePauseControlsTest {

    private val app = object : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this)
    }

    private val formFactors = listOf(FormFactor.Phone, FormFactor.TV)

    @Test
    fun `a pause from outside the controls brings them up`() =
        assertEquals(emptyList(), formFactors.mapNotNull { formFactor ->
            playing(formFactor) { player ->
                player.pause()
                waitForIdle()
                "$formFactor: controls stayed hidden".takeUnless { titleShown() }
            }
        })

    @Test
    fun `buffering is not a pause`() =
        assertEquals(emptyList(), formFactors.mapNotNull { formFactor ->
            playing(formFactor) { player ->
                player.isPlaying.value = false
                player.state.value = PlayerState.BUFFERING
                waitForIdle()
                "$formFactor: controls came up".takeIf { titleShown() }
            }
        })

    @Test
    fun `coming back to a paused title brings up controls the viewer had put away`() =
        playing(FormFactor.Phone) { player ->
            player.pause()
            waitForIdle()
            onRoot().performTouchInput { click(Offset(width * 0.1f, height * 0.4f)) }
            mainClock.advanceTimeBy(1_000)
            waitForIdle()
            assertEquals(false, titleShown(), "the tap did not put the controls away")
            leaveAndReturn()
            assertEquals(true, titleShown(), "controls stayed hidden over a paused title")
        }

    @Test
    fun `coming back to a playing title leaves the picture clear`() =
        assertEquals(emptyList(), formFactors.mapNotNull { formFactor ->
            playing(formFactor) {
                leaveAndReturn()
                "$formFactor: controls came up".takeIf { titleShown() }
            }
        })

    private fun ComposeUiTest.leaveAndReturn() {
        runOnUiThread {
            app.lifecycle.currentState = Lifecycle.State.CREATED
            app.lifecycle.currentState = Lifecycle.State.RESUMED
        }
        waitForIdle()
    }

    private fun <T> playing(formFactor: FormFactor, test: ComposeUiTest.(FakePlayer) -> T): T {
        var result: Result<T>? = null
        runUiTest {
            val player = FakePlayer().apply {
                durationMs.value = 1_800_000
                currentMs.value = 600_000
                positionReported.value = true
                isPlaying.value = true
                state.value = PlayerState.PLAYING
            }
            val state = GlobalPlayerState().apply {
                mediaType = "episode"
                mediaId = "ep-1"
                sessionId = "sess-1"
                title = "Slough House"
                isFullscreen = true
            }
            app.lifecycle.currentState = Lifecycle.State.RESUMED
            setContent {
                Box(Modifier.size(960.dp, 540.dp)) {
                    CompositionLocalProvider(LocalLifecycleOwner provides app) {
                        FocusScopeHost(id = "test", store = FocusScopeStore()) {
                            KobappTheme(formFactor = formFactor) {
                                PersistentVideoSurface(
                                    player = player,
                                    state = state,
                                    api = KobblerApi(HttpClient(), "http://127.0.0.1:1", "token"),
                                    formFactor = formFactor,
                                    onToggleFullscreen = null,
                                    isFullscreen = true,
                                    scope = CoroutineScope(Dispatchers.Unconfined),
                                    videoSurface = { },
                                )
                            }
                        }
                    }
                }
            }
            waitForIdle()
            check(!titleShown()) { "$formFactor: controls shown before the pause" }
            result = runCatching { test(player) }
        }
        return result!!.getOrThrow()
    }

    private fun ComposeUiTest.titleShown() =
        onAllNodesWithText("Slough House").fetchSemanticsNodes().isNotEmpty()
}
