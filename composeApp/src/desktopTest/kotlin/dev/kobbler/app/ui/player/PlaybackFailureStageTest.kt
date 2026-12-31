package dev.kobbler.app.ui.player

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.kobbler.app.data.ApiException
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.kobfocus.FocusScopeHost
import dev.kobbler.kobfocus.FocusScopeStore
import io.ktor.client.HttpClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * A failure is shown where the playback was: over the player's last frame when there is a
 * player, and in the player's place, over the title's art, when it never got that far.
 */
@OptIn(ExperimentalTestApi::class)
class PlaybackFailureStageTest {

    private val api = KobblerApi(HttpClient(), "http://127.0.0.1:1", "token")

    private fun SemanticsNodeInteractionsProvider.button(label: String) = onNode(hasClickAction() and (hasText(label) or hasContentDescription(label)))

    private fun inPlayer(state: GlobalPlayerState, fail: GlobalPlayerState.() -> Unit, check: SemanticsNodeInteractionsProvider.() -> Unit) = runUiTest {
        setContent {
            FocusScopeHost(id = "test", store = FocusScopeStore()) {
                KobappTheme(formFactor = FormFactor.TV) {
                    FullscreenVideoPlayer(
                        player = FakePlayer().apply { durationMs.value = 600_000 },
                        state = state,
                        api = api,
                        formFactor = FormFactor.TV,
                        onBack = {},
                        videoSurface = { },
                    )
                }
            }
        }
        waitForIdle()
        runOnIdle { state.fail() }
        waitForIdle()
        check()
    }

    @Test
    fun `a film that stops shows its error in the player, with the remote on Try again`() {
        val state = GlobalPlayerState().apply { mediaType = "movie"; mediaId = "m"; sessionId = "s"; title = "Film"; isFullscreen = true }
        inPlayer(state, { failWith(IllegalStateException("decoder died"), listOf("Movie: Film")) }) {
            onNodeWithText("Couldn't play this").assertIsDisplayed()
            onNodeWithText("The player couldn't open the stream.").assertIsDisplayed()
            onAllNodesWithText("decoder died", substring = true).assertCountEquals(0)
            button("Try again").assertIsFocused()
            button("Back").performClick()
        }
        assertNull(state.loadingError)
    }

    @Test
    fun `a channel that will not tune says why in the player`() {
        val state = GlobalPlayerState().apply { mediaType = "livetv"; mediaId = "c1"; title = "7HD"; isFullscreen = true }
        inPlayer(state, { failWith(ApiException(502, "Bad Gateway", "The tuner refused 7HD (801)")) }) {
            onNodeWithText("Couldn't tune in").assertIsDisplayed()
            onNodeWithText("Couldn't tune 7HD. The tuner refused 7HD (801)").assertIsDisplayed()
            button("Try again").assertIsFocused()
        }
    }

    @Test
    fun `a start that failed before the player opened shows in its place`() = runUiTest {
        val state = GlobalPlayerState().apply {
            beginPreparing(id = "m", newTitle = "Film", newSubtitle = null, newPosterUrl = null)
            failWith(IllegalStateException("No stream available"))
        }
        assertEquals(false, state.failureShowsInPlayer(hasPlayer = true))
        setContent {
            FocusScopeHost(id = "test", store = FocusScopeStore()) {
                KobappTheme(formFactor = FormFactor.TV) {
                    PlaybackFailureStage(state, player = null, api = api)
                }
            }
        }
        waitForIdle()
        onNodeWithText("The player couldn't open the stream.").assertIsDisplayed()
        onAllNodesWithText("Try again").assertCountEquals(0)
        button("Back").assertIsFocused()
        button("Back").performClick()
        assertNull(state.loadingError)
    }

    @Test
    fun `only a fullscreen player with something loaded holds the error itself`() {
        val cases = mapOf<String, GlobalPlayerState.() -> Unit>(
            "playing fullscreen" to { mediaType = "movie"; mediaId = "m"; isFullscreen = true },
            "mini player" to { mediaType = "movie"; mediaId = "m"; isMiniPlayer = true },
            "nothing loaded" to { },
        )
        val held = cases.mapValues { (_, setup) ->
            GlobalPlayerState().apply { setup(); failWith(IllegalStateException("x")) }.failureShowsInPlayer(hasPlayer = true)
        }
        assertEquals(mapOf("playing fullscreen" to true, "mini player" to false, "nothing loaded" to false), held)
    }
}
