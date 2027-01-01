package dev.kobbler.app.ui.player

import dev.kobbler.app.runUiTest
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.kobfocus.FocusScopeHost
import dev.kobbler.kobfocus.FocusScopeStore
import dev.kobbler.kobplayer.PlayerState
import dev.kobbler.kobplayer.ui.TITLE_BRANDING_TAG
import io.ktor.client.HttpClient
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Between the tap and the first frame the viewer used to look at a black surface — through
 * the search, the resolve and a slow server — with nothing to say any of it was moving.
 * The title's logo breathes there instead, with a quiet line under it saying what is
 * happening, until a picture is up.
 */
@OptIn(ExperimentalTestApi::class)
class StartShellTest {

    private fun shell(
        state: GlobalPlayerState,
        player: FakePlayer = FakePlayer(),
        assertions: ComposeUiTest.() -> Unit,
    ) = runUiTest {
        mainClock.autoAdvance = false
        setContent {
            Box(Modifier.size(960.dp, 540.dp)) {
                FocusScopeHost(id = "test", store = FocusScopeStore()) {
                    KobappTheme(formFactor = FormFactor.TV) {
                        FullscreenVideoPlayer(
                            player = player.apply { durationMs.value = 9_444_000 },
                            state = state,
                            api = KobblerApi(HttpClient(), "http://127.0.0.1:1", "token"),
                            formFactor = FormFactor.TV,
                            onBack = {},
                            isFullscreen = true,
                            videoSurface = { },
                            onOpenGuide = {},
                        )
                    }
                }
            }
        }
        repeat(4) { mainClock.advanceTimeByFrame() }
        assertions()
    }

    private fun finding() = GlobalPlayerState().apply {
        beginPreparing(
            id = "discover:tmdb:1:1:1",
            newTitle = "Slow Horses",
            newSubtitle = "S1 E1",
            newPosterUrl = "http://127.0.0.1:1/poster.jpg",
            newBackdropUrl = "http://127.0.0.1:1/backdrop.jpg",
            note = "Finding a stream…",
        )
    }

    private fun starting(wait: StartWait? = null, debrid: Boolean = true) = GlobalPlayerState().apply {
        isDebrid = debrid
        mediaType = "episode"
        mediaId = "ep-1"
        sessionId = "s1"
        title = "Slow Horses"
        subtitle = "S1 E1"
        backdropUrl = "http://127.0.0.1:1/backdrop.jpg"
        isFullscreen = true
        isStarting = true
        startWait = wait
    }

    private fun loadEpisode(state: GlobalPlayerState) = runBlocking {
        state.load(
            player = FakePlayer(), api = KobblerApi(HttpClient(), "http://127.0.0.1:1", "token"),
            type = "episode", id = "ep-1",
            streamUrl = "http://127.0.0.1:1/stream", newSessionId = "s1",
            newTitle = "Slow Horses", newSubtitle = null,
            newPosterUrl = "http://127.0.0.1:1/poster.jpg", newLogoUrl = null,
            destination = null,
        )
    }

    private fun continuingLocal() = GlobalPlayerState().apply {
        beginPreparing(
            id = "/movies/m1",
            newTitle = "Arrival",
            newSubtitle = null,
            newPosterUrl = "http://127.0.0.1:1/poster.jpg",
            newLogoUrl = "http://127.0.0.1:1/logo.png",
            stream = false,
        )
    }

    @Test
    fun `a remote stands on another stream from the search to the first picture`() {
        val state = finding().apply {
            onChooseRelease = {}
            onSwitchStream = {}
        }
        shell(state) {
            fun assertStands(stage: String) {
                mainClock.advanceTimeBy(1_500)
                assertTrue(onAllNodes(hasText(CHOOSE_STREAM) and isFocused()).fetchSemanticsNodes().isNotEmpty(), "focus is elsewhere $stage")
            }
            assertStands("while the stream is found")
            runOnUiThread {
                state.isDebrid = true
                state.mediaType = "episode"
                state.mediaId = "ep-1"
                state.sessionId = "s1"
                state.isPreparing = false
                state.isStarting = true
            }
            assertStands("once it is loading")
        }
    }

    private fun underTitle(text: String) = hasText(text) and hasAnyAncestor(hasTestTag(TITLE_BRANDING_TAG))

    private fun titleBounds(state: GlobalPlayerState): DpRect {
        lateinit var bounds: DpRect
        shell(state) { bounds = onAllNodes(underTitle("Slow Horses"))[0].getBoundsInRoot() }
        return bounds
    }

    @Test
    fun `the title holds still when a status line comes and goes under it`() {
        val cases = mapOf(
            "a slow start's bar" to starting(StartWait.Stuck),
            "caching" to finding().apply {
                beginCachingPreparation(onCancel = {}, onChooseRelease = {})
                cachingNote = "Queued on Real-Debrid — it hasn't started downloading yet"
            },
        )
        val still = titleBounds(starting())
        // Centring rounds to a pixel either way, depending on the machine's fonts.
        for ((name, state) in cases) {
            val bounds = titleBounds(state)
            assertEquals(still.left.value, bounds.left.value, 1f, "the title moved sideways for $name")
            assertEquals(still.top.value, bounds.top.value, 1f, "the title moved up or down for $name")
        }
    }

    private fun playingWithoutPicture() = FakePlayer().apply {
        state.value = PlayerState.PLAYING
        isPlaying.value = true
    }

    @Test
    fun `the title stays up until the first picture, not just until the player says it is playing`() {
        val player = playingWithoutPicture()
        shell(starting(debrid = false).apply { isStarting = false }, player) {
            onNodeWithTag(TITLE_BRANDING_TAG).assertExists()
            player.positionReported.value = true
            mainClock.advanceTimeBy(1_000)
            onNodeWithTag(TITLE_BRANDING_TAG).assertDoesNotExist()
        }
    }

    @Test
    fun `a title already showing pictures is not branded again when the player comes back`() {
        val player = FakePlayer().apply {
            state.value = PlayerState.PAUSED
            currentMs.value = 1_380_000
            positionReported.value = true
        }
        shell(starting(debrid = false).apply { isStarting = false }, player) {
            mainClock.advanceTimeBy(1_000)
            onNodeWithTag(TITLE_BRANDING_TAG).assertDoesNotExist()
        }
    }

    @Test
    fun `a library file loaded after a stream sheds the stream's words`() {
        val state = finding().also { loadEpisode(it) }
        runBlocking {
            state.load(
                player = FakePlayer(), api = KobblerApi(HttpClient(), "http://127.0.0.1:1", "token"),
                type = "episode", id = "ep-2",
                streamUrl = "http://127.0.0.1:1/stream2", newSessionId = "s2",
                newTitle = "Slow Horses", newSubtitle = null,
                newPosterUrl = "http://127.0.0.1:1/poster.jpg", newLogoUrl = null,
                destination = null,
            )
        }
        shell(state) {
            onNodeWithTag(TITLE_BRANDING_TAG).assertExists()
            onNodeWithText("Starting…").assertDoesNotExist()
        }
    }

    @Test
    fun `a library file opens on its title alone`() = shell(starting(debrid = false)) {
        onNode(underTitle("Slow Horses")).assertExists()
        onNodeWithText("Starting…").assertDoesNotExist()
    }

    @Test
    fun `resuming a library file raises no stream shell while it resolves`() = shell(continuingLocal()) {
        // Its name only stands in once the logo has failed to load, which happens off the test's clock.
        repeat(200) {
            if (onAllNodes(underTitle("Arrival")).fetchSemanticsNodes().isNotEmpty()) return@repeat
            Thread.sleep(20)
            mainClock.advanceTimeByFrame()
        }
        onNode(underTitle("Arrival")).assertExists()
        onNodeWithText("Searching…").assertDoesNotExist()
        onNodeWithText("Choose another stream").assertDoesNotExist()
    }

    @Test
    fun `a start called off forgets its logo`() {
        assertNull(continuingLocal().apply { cancelPreparing() }.logoUrl)
    }

    @Test
    fun `a cached stream opens on its title alone`() {
        val state = finding().also { loadEpisode(it) }
        shell(state) {
            onNode(underTitle("Slow Horses")).assertIsDisplayed()
            onNodeWithText("Starting…").assertDoesNotExist()
        }
    }

    @Test
    fun `the search is the title alone, not a dialog`() = shell(finding()) {
        onNode(underTitle("Slow Horses")).assertIsDisplayed()
        onNodeWithText("Searching…").assertDoesNotExist()
        onNodeWithText("Finding a stream…").assertDoesNotExist()
        onNodeWithText("Cancel").assertDoesNotExist()
        mainClock.advanceTimeBy(1_000)
        onNodeWithText("Cancel").assertIsDisplayed()
    }

    @Test
    fun `everything a start says is in the bottom left corner, the way on before the way out`() = shell(finding().apply { onChooseRelease = {} }) {
        mainClock.advanceTimeBy(1_000)
        val title = onNode(underTitle("Slow Horses")).getBoundsInRoot()
        val choose = onNodeWithText("Choose another stream").getBoundsInRoot()
        val cancel = onNodeWithText("Cancel").getBoundsInRoot()
        assertTrue(title.left < 60.dp && title.top > 270.dp, "the title is at $title")
        assertTrue(choose.top > title.bottom && choose.left < cancel.left && choose.top == cancel.top, "$choose, $cancel under $title")
        assertTrue(cancel.bottom < 540.dp)
    }

    @Test
    fun `a stream that drops mid-play still says it is reconnecting`() {
        val state = starting().apply {
            isStarting = false
            recoveryNotice = true
            isPreparing = true
            preparingNote = RECONNECTING_NOTE
        }
        shell(state) {
            onNodeWithText(RECONNECTING_NOTE).assertIsDisplayed()
            onNodeWithText("Searching…").assertDoesNotExist()
        }
    }

    @Test
    fun `back while a stream is being found stops the search, not just the shell`() {
        var cancelled = false
        val state = finding().apply { onPreparingCancel = { cancelled = true } }
        state.back(FakePlayer(), KobblerApi(HttpClient(), "http://127.0.0.1:1", "token"), FormFactor.TV, kotlinx.coroutines.MainScope())
        assertTrue(cancelled, "back left the search running")
    }

    @Test
    fun `back with no search hook still takes the shell down`() {
        val state = finding()
        state.back(FakePlayer(), KobblerApi(HttpClient(), "http://127.0.0.1:1", "token"), FormFactor.TV, kotlinx.coroutines.MainScope())
        assertTrue(!state.isPreparing && !state.isFullscreen, "the shell stayed up")
    }

    private fun bar(range: ProgressBarRangeInfo) = hasProgressBarRangeInfo(range) and hasAnyAncestor(hasTestTag(TITLE_BRANDING_TAG))

    private val anyBar = SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo) and
        hasAnyAncestor(hasTestTag(TITLE_BRANDING_TAG))

    @Test
    fun `an opening stream shows its title without a status`() = shell(starting()) {
        onNode(underTitle("Slow Horses")).assertIsDisplayed()
        onNodeWithText("Starting…").assertDoesNotExist()
        onNode(anyBar).assertDoesNotExist()
    }

    @Test
    fun `a slow start spins without words until data arrives`() = shell(starting(StartWait.Slow)) {
        onNode(bar(ProgressBarRangeInfo.Indeterminate)).assertIsDisplayed()
        onNodeWithText("Buffering", substring = true).assertDoesNotExist()
        onNodeWithText(STILL_CONNECTING_NOTE).assertDoesNotExist()
    }

    @Test
    fun `a slow start's bar fills with the player's buffer`() {
        val player = FakePlayer().apply { bufferPercent.value = 0.4f }
        shell(starting(StartWait.Slow), player) {
            mainClock.advanceTimeBy(1_000)
            onNode(bar(ProgressBarRangeInfo(0.4f, 0f..1f))).assertIsDisplayed()
        }
    }

    @Test
    fun `a start that has gone quiet says it is still connecting`() = shell(starting(StartWait.Stuck)) {
        onNode(bar(ProgressBarRangeInfo.Indeterminate)).assertIsDisplayed()
        onNode(underTitle(STILL_CONNECTING_NOTE)).assertIsDisplayed()
    }

    @Test
    fun `a quiet start whose data has begun shows the fill, not the apology`() {
        val player = FakePlayer().apply { bufferPercent.value = 0.6f }
        shell(starting(StartWait.Stuck), player) {
            mainClock.advanceTimeBy(1_000)
            onNode(bar(ProgressBarRangeInfo(0.6f, 0f..1f))).assertIsDisplayed()
            onNodeWithText(STILL_CONNECTING_NOTE).assertDoesNotExist()
        }
    }

    @Test
    fun `caching says it is queued under the title and offers another release`() {
        var chose = false
        val state = finding().apply {
            beginCachingPreparation(onCancel = {}, onChooseRelease = { chose = true })
            cachingNote = "Queued on Real-Debrid — it hasn't started downloading yet"
        }
        shell(state) {
            onNodeWithTag(TITLE_BRANDING_TAG).assertExists()
            assertEquals(1, onAllNodes(hasText("Slow Horses")).fetchSemanticsNodes().size, "the title is said twice")
            onNodeWithText("Queued on Real-Debrid — it hasn't started downloading yet").assertIsDisplayed()
            mainClock.advanceTimeBy(1_000)
            onNodeWithText("Cancel").assertIsDisplayed()
            onNodeWithText("Choose another stream").performClick()
            assertTrue(chose, "the release picker was not offered")
        }
    }

    @Test
    fun `caching without a picker offers only cancel`() {
        val state = finding().apply { beginCachingPreparation(onCancel = {}) }
        shell(state) {
            mainClock.advanceTimeBy(1_000)
            onNodeWithText("Cancel").assertIsDisplayed()
            onNodeWithText("Choose another stream").assertDoesNotExist()
        }
    }
}
