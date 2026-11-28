package dev.kobbler.app.ui.player

import androidx.compose.ui.test.ExperimentalTestApi
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.platform.PlaybackLifecycle
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.kobfocus.FocusScopeHost
import dev.kobbler.kobfocus.FocusScopeStore
import io.ktor.client.HttpClient
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A phone is held in landscape only while there is video to watch. A failed start left the
 * player up under its error dialog, and with it the lock: the dialog came up sideways and
 * the app stayed sideways until the player was closed.
 */
@OptIn(ExperimentalTestApi::class)
class PlayerErrorOrientationTest {

    private val failures: Map<String, GlobalPlayerState.() -> Unit> = mapOf(
        "session failure" to { failWith(IllegalStateException("no stream")) },
        "player failure" to { reportPlayerFailure(IllegalStateException("decoder died")) },
    )

    private fun locks(fail: GlobalPlayerState.() -> Unit): List<Boolean> {
        val seen = mutableListOf<Boolean>()
        runUiTest {
            val state = GlobalPlayerState().apply { mediaType = "movie"; mediaId = "m"; sessionId = "s"; title = "Film" }
            setContent {
                FocusScopeHost(id = "test", store = FocusScopeStore()) {
                    KobappTheme(formFactor = FormFactor.Phone) {
                        FullscreenVideoPlayer(
                            player = FakePlayer().apply { durationMs.value = 600_000 },
                            state = state,
                            api = KobblerApi(HttpClient(), "http://127.0.0.1:1", "token"),
                            formFactor = FormFactor.Phone,
                            onBack = {},
                            videoSurface = { },
                        )
                    }
                }
            }
            waitForIdle()
            seen += PlaybackLifecycle.fullscreenMode
            state.fail()
            waitForIdle()
            seen += PlaybackLifecycle.fullscreenMode
            state.loadingError = null
            waitForIdle()
            seen += PlaybackLifecycle.fullscreenMode
        }
        return seen
    }

    @Test
    fun `a start that found nothing to play takes the player down with it`() {
        val starts: Map<String, GlobalPlayerState.() -> Unit> = mapOf(
            "preparing shell" to { beginPreparing(id = "m", newTitle = "Film", newSubtitle = null, newPosterUrl = null) },
            "cold play" to { isFullscreen = true },
        )
        val left = starts.mapValues { (_, start) ->
            GlobalPlayerState().apply {
                start()
                failWith(IllegalStateException("No stream available"))
                loadingError = null
            }.playerMode
        }
        assertEquals(starts.mapValues { PlayerMode.Hidden }, left)
    }

    @Test
    fun `an error lets go of landscape, and a retry takes it back`() {
        val expected = failures.mapValues { listOf(true, false, true) }
        assertEquals(expected, failures.mapValues { (_, fail) -> locks(fail) })
    }
}
