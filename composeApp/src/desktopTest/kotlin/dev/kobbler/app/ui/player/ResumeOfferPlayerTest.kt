package dev.kobbler.app.ui.player

import dev.kobbler.app.runUiTest
import dev.kobbler.app.UiTimeoutMs
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.SkipSegment
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.kobfocus.FocusScopeHost
import dev.kobbler.kobfocus.FocusScopeStore
import dev.kobbler.kobplayer.PlayerState
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Carrie 1x01's shape: a 3311 s episode whose crawl starts at 3131 s, watched to 2990 s —
 * past the 90% mark, so the server called it finished, and the play opens at the top.
 */
@OptIn(ExperimentalTestApi::class)
class ResumeOfferPlayerTest {

    private val credits = SkipSegment("credits", startSeconds = 3131.0, endSeconds = 3311.0)

    private fun playing(
        savedSeconds: Int,
        openedAtMs: Long = 2_000L,
        formFactor: FormFactor = FormFactor.TV,
        state: GlobalPlayerState = GlobalPlayerState(),
        test: ComposeUiTest.(FakePlayer) -> Unit,
    ) = StubServer(
        mapOf("/api/v1/admin/tv/episodes/ep-1/watch-state" to { _ -> """{"position_seconds":$savedSeconds,"watched":true}""" }),
    ).use { server ->
        runUiTest(width = 1920, height = 1080) {
            val player = FakePlayer().apply {
                durationMs.value = 3_311_000L
                currentMs.value = openedAtMs
                isPlaying.value = true
                this.state.value = PlayerState.PLAYING
            }
            state.apply {
                mediaType = "episode"
                mediaId = "ep-1"
                sessionId = "sess-1"
                title = "Episode"
                skipSegments = listOf(credits)
                isFullscreen = true
            }
            setContent {
                Box(Modifier.size(960.dp, 540.dp)) {
                    FocusScopeHost(id = "test", store = FocusScopeStore()) {
                        KobappTheme(formFactor = formFactor) {
                            PersistentVideoSurface(
                                player = player,
                                state = state,
                                api = KobblerApi(HttpClient(), server.url, "token"),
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
            test(player)
        }
    }

    private fun ComposeUiTest.offered(): Boolean {
        mainClock.advanceTimeBy(200)
        return runCatching {
            waitUntil(timeoutMillis = UiTimeoutMs) {
                onAllNodesWithText("Resume from 49:50", substring = true).fetchSemanticsNodes().isNotEmpty()
            }
        }.isSuccess
    }

    private fun FakePlayer.resumed() = calls.any { it == "seek:2990000" }

    @Test
    fun `the offer resumes on its own once the countdown runs out`() = playing(2990) { player ->
        assertTrue(offered(), "no offer")
        onNodeWithText("Resume from 49:50 (5)").assertExists()
        mainClock.advanceTimeBy(5_500)
        waitForIdle()
        assertTrue(player.resumed(), "countdown did not resume: ${player.calls}")
        assertTrue(onAllNodesWithText("Resume from", substring = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `ok on a remote resumes straight away`() = playing(2990) { player ->
        assertTrue(offered(), "no offer")
        onNodeWithText("Resume from", substring = true).assertIsFocused()
        onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        mainClock.advanceTimeBy(300)
        waitForIdle()
        assertTrue(player.resumed(), "OK did not resume: ${player.calls}")
    }

    private fun ComposeUiTest.press(key: Key) {
        onRoot().performKeyInput { pressKey(key) }
        mainClock.advanceTimeBy(300)
        waitForIdle()
    }

    private fun FakePlayer.sought() = calls.any { it.startsWith("seek:") }

    private fun ComposeUiTest.assertNoOffer() =
        assertTrue(onAllNodesWithText("Resume from", substring = true).fetchSemanticsNodes().isEmpty(), "still offered")

    @Test
    fun `arrows walk between the answers and ok on cancel keeps playing from the top`() {
        for (formFactor in listOf(FormFactor.TV, FormFactor.Desktop)) playing(2990, formFactor = formFactor) { player ->
            assertTrue(offered(), "no offer")
            press(Key.DirectionRight)
            onNodeWithText("Cancel").assertIsFocused()
            press(Key.DirectionLeft)
            onNodeWithText("Resume from", substring = true).assertIsFocused()
            press(Key.DirectionLeft)
            press(Key.DirectionRight)
            press(Key.DirectionRight)
            onNodeWithText("Cancel").assertIsFocused()
            press(Key.Enter)
            mainClock.advanceTimeBy(20_000)
            waitForIdle()
            assertNoOffer()
            assertFalse(player.sought(), "$formFactor moved the playhead: ${player.calls}")
        }
    }

    @Test
    fun `a viewer who is choosing is never moved, and an unanswered offer goes away`() {
        for (key in listOf(Key.DirectionRight, Key.DirectionUp)) playing(2990) { player ->
            assertTrue(offered(), "no offer")
            press(key)
            mainClock.advanceTimeBy(7_000)
            waitForIdle()
            onNodeWithText("Resume from 49:50").assertExists()
            mainClock.advanceTimeBy(20_000)
            waitForIdle()
            assertNoOffer()
            assertFalse(player.sought(), "$key: ${player.calls}")
        }
    }

    @Test
    fun `back declines the offer and stays in the player`() {
        val state = GlobalPlayerState()
        playing(2990, state = state) { player ->
            assertTrue(offered(), "no offer")
            press(Key.Back)
            assertNoOffer()
            assertTrue(state.isFullscreen, "back left the player")
            mainClock.advanceTimeBy(6_000)
            waitForIdle()
            assertFalse(player.sought(), "${player.calls}")
        }
    }

    @Test
    fun `credits found after the offer was made withdraw it`() {
        val state = GlobalPlayerState()
        playing(2990, state = state) { player ->
            assertTrue(offered(), "no offer")
            state.skipSegments = listOf(SkipSegment("credits", startSeconds = 2900.0, endSeconds = 3311.0))
            mainClock.advanceTimeBy(6_000)
            waitForIdle()
            assertNoOffer()
            assertFalse(player.sought(), "${player.calls}")
        }
    }

    @Test
    fun `cancel keeps playing from the top`() = playing(2990) { player ->
        assertTrue(offered(), "no offer")
        onNodeWithText("Cancel").performClick()
        mainClock.advanceTimeBy(6_000)
        waitForIdle()
        assertFalse(player.resumed(), "resumed after cancel: ${player.calls}")
        assertTrue(onAllNodesWithText("Resume from", substring = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `nothing is offered for a title finished in its credits or opened part way`() {
        playing(3140) { player ->
            assertFalse(offered(), "offered a position inside the credits")
            assertFalse(player.calls.any { it.startsWith("seek:") })
        }
        playing(2990, openedAtMs = 1_200_000L) { _ ->
            assertFalse(offered(), "offered over a resumed play")
        }
    }
}
