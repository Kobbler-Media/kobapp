package dev.kobbler.app.ui.detail

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.StreamOption
import dev.kobbler.app.data.StreamQuality
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.detail.tvshow.press
import dev.kobbler.app.ui.navigation.BackInterceptors
import dev.kobbler.app.ui.navigation.LocalBackInterceptors
import dev.kobbler.app.ui.player.PLAYBACK_WORKED
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class StreamOptionsPageTest {

    private val remux = StreamOption(
        id = "remux", releaseTitle = "Dune.Part.Two.2024.2160p.UHD.BluRay.REMUX.DV.HDR10.HEVC.TrueHD.Atmos.7.1-FraMeSToR",
        size = 78_000_000_000, indexer = "hash_index:torrentio", releaseKey = "h1",
        quality = StreamQuality("2160p", "HEVC", "DV", "TrueHD Atmos"), qualityJson = null,
        totalScore = 0.97, debridProvider = "Real-Debrid", debridProviderId = "rd", cached = true,
        sourceType = "torrent", fileId = null, publishDate = null, playback = PLAYBACK_WORKED,
        group = "played", audioLanguages = listOf("en", "es"),
    )
    private val web = remux.copy(
        id = "web", releaseTitle = "Dune.Part.Two.2024.1080p.WEB-DL.DDP5.1.H.264-FLUX", size = 9_400_000_000,
        quality = StreamQuality("1080p", "H.264", null, "DD+ 5.1"), cached = false, playback = null,
        group = "uncached", audioLanguages = emptyList(), indexer = "hash_index:dmm",
    )

    private class Page {
        val backs = BackInterceptors()
        var dismissed = 0
        lateinit var focus: FocusManager
        val picked = mutableListOf<String>()
        val reports = mutableListOf<Pair<String, Boolean>>()
        var open by mutableStateOf(true)
        var options by mutableStateOf(emptyList<StreamOption>())
    }

    private fun DesktopComposeUiTest.showPage(formFactor: FormFactor, options: List<StreamOption> = listOf(remux, web), playing: StreamOption? = null): Page {
        val page = Page()
        page.options = options
        setContent {
            CompositionLocalProvider(LocalBackInterceptors provides page.backs) {
                KobappTheme(formFactor = formFactor) {
                    page.focus = LocalFocusManager.current
                    if (page.open) StreamOptionsOverlay(
                        options = page.options,
                        errors = emptyList(),
                        loading = false,
                        onSelect = { page.picked += it.id },
                        playing = playing,
                        onReports = { sent -> page.reports += sent.map { it.option.id to it.bad } },
                        onDismiss = { page.dismissed++; page.open = false },
                    )
                }
            }
        }
        waitForIdle()
        mainClock.advanceTimeBy(400)
        waitForIdle()
        return page
    }

    @Test
    fun `a phone closes the list from its foot, by the thumb`() = runUiTest(412, 900) {
        val page = showPage(FormFactor.Phone)
        val close = onNodeWithContentDescription("Close streams").getBoundsInRoot()
        assertTrue(close.bottom > 840.dp && close.right > 350.dp, "close is at $close")
        onNodeWithContentDescription("Close streams").performClick()
        waitForIdle()
        assertEquals(1, page.dismissed)
    }

    @Test
    fun `back leaves the page from the remote on tv, which has no button`() = runUiTest(1280, 720) {
        val page = showPage(FormFactor.TV)
        assertEquals(0, onAllNodesWithContentDescription("Back").fetchSemanticsNodes().size)
        assertTrue(page.backs.consume())
        assertEquals(1, page.dismissed)
    }

    @Test
    fun `a row spells out quality, size, source, availability and language apart from its release name`() {
        for ((ff, size) in listOf(FormFactor.Phone to (412 to 900), FormFactor.TV to (1280 to 720))) runUiTest(size.first, size.second) {
            showPage(ff)
            for (word in listOf("2160p", "DV", "HEVC", "TrueHD Atmos", "EN ES", "Torrentio", "72.6 GB")) {
                onAllNodesWithText(word, substring = true, useUnmergedTree = true).onFirst().assertIsDisplayed()
            }
            onNodeWithText(remux.releaseTitle, useUnmergedTree = true).assertIsDisplayed()
            onAllNodesWithText("match", substring = true).assertCountEquals(0)
        }
    }

    @Test
    fun `only a stream that must be downloaded first is marked, not one that can play`() {
        for ((ff, size) in listOf(FormFactor.Phone to (412 to 900), FormFactor.TV to (1280 to 720))) runUiTest(size.first, size.second) {
            val usenet = web.copy(id = "usenet", releaseKey = "h2", releaseTitle = "Usenet.Post", sourceType = "usenet", group = "available", availability = "likely")
            val absent = web.copy(id = "absent", releaseKey = "h3", releaseTitle = "Not.Held", availability = "uncached")
            showPage(ff, listOf(remux, usenet, absent))
            onAllNodesWithContentDescription("Needs downloading", useUnmergedTree = true).assertCountEquals(1)
            onAllNodesWithText("Ready").assertCountEquals(0)
            onNodeWithText("3 streams, 2 ready", substring = true).assertIsDisplayed()
        }
    }

    @Test
    fun `copies share one row, and a torrent says how many seed it`() {
        for ((ff, size) in listOf(FormFactor.Phone to (412 to 900), FormFactor.TV to (1280 to 720))) runUiTest(size.first, size.second) {
            val post = web.copy(id = "post", releaseTitle = "Dune.Part.Two.2024.1080p.WEB-DL-NZB", sourceType = "usenet", indexer = "NZBgeek", group = "available")
            showPage(ff, listOf(remux.copy(seeders = 42), post, post.copy(id = "copy", indexer = "altHUB", copyOf = "post")))
            onAllNodesWithText(post.releaseTitle, useUnmergedTree = true).assertCountEquals(1)
            onAllNodesWithText("NZBgeek +1", substring = true, useUnmergedTree = true).onFirst().assertIsDisplayed()
            onNodeWithContentDescription("42 seeders", useUnmergedTree = true).assertIsDisplayed()
            onNodeWithText("2 streams", substring = true).assertIsDisplayed()
        }
    }

    @Test
    fun `marks are sent when the list closes, and one taken back is not sent`() = runUiTest(412, 900) {
        val other = web.copy(id = "other", releaseKey = "h3", releaseTitle = "Other.Copy")
        val page = showPage(FormFactor.Phone, listOf(remux, web.copy(releaseKey = "h2", reportedBad = true, playback = "failed", group = "failed"), other))
        onNodeWithText("Marked bad", substring = true).assertIsDisplayed()

        onNodeWithContentDescription("Undo report").performClick()
        onAllNodesWithContentDescription("Report bad copy")[0].performClick()
        onAllNodesWithContentDescription("Report bad copy")[1].performClick()
        onAllNodesWithContentDescription("Undo report")[1].performClick()
        waitForIdle()
        assertEquals(emptyList(), page.reports.toList(), "sent before the list closed")

        onNodeWithContentDescription("Close streams").performClick()
        waitForIdle()
        assertEquals(setOf("remux" to true, "web" to false), page.reports.toSet())
        assertEquals(emptyList(), page.picked.toList())
    }

    @Test
    fun `closing with the playing copy marked bad moves on to the next ready one`() = runUiTest(412, 900) {
        val next = remux.copy(id = "next", releaseKey = "h2", releaseTitle = "Next.Ready.Copy", playback = null, group = "played")
        val page = showPage(FormFactor.Phone, listOf(remux, next), playing = remux)
        onAllNodesWithContentDescription("Report bad copy")[0].performClick()
        onNodeWithContentDescription("Close streams").performClick()
        waitForIdle()
        assertEquals(listOf("next"), page.picked.toList())
    }

    @Test
    fun `streams that arrive later leave focus on the row the viewer moved to`() = runUiTest(1280, 720) {
        val page = showPage(FormFactor.TV)
        runOnIdle { page.focus.moveFocus(FocusDirection.Down) }
        waitForIdle()
        onNode(isFocused() and hasText(web.releaseTitle)).assertExists()
        page.options = page.options + web.copy(id = "late", releaseKey = "h9", releaseTitle = "Late.Copy")
        waitForIdle()
        mainClock.advanceTimeBy(400)
        waitForIdle()
        onNodeWithText("Late.Copy").assertExists()
        onNode(isFocused() and hasText(web.releaseTitle)).assertExists("the update took focus back to the first row")
        press(Key.Enter)
        assertEquals(listOf("web"), page.picked.toList())
    }

    @Test
    fun `the list opens on the stream that is playing, however far down it is`() = runUiTest(1280, 720) {
        val many = (1..40).map { web.copy(id = "o$it", releaseKey = "k$it", releaseTitle = "Copy.$it.end") }
        showPage(FormFactor.TV, many, playing = many[34])
        onNode(isFocused() and hasText("Copy.35.end")).assertIsDisplayed()
    }

    @Test
    fun `a remote reaches the report button from its row`() = runUiTest(1280, 720) {
        val page = showPage(FormFactor.TV)
        runOnIdle { page.focus.moveFocus(FocusDirection.Right) }
        waitForIdle()
        // The button's label is up as a window of its own, which takes no keys.
        onAllNodes(isRoot()).onFirst().performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        onNodeWithText("Marked bad", substring = true).assertIsDisplayed()
        assertTrue(page.backs.consume())
        waitForIdle()
        assertEquals(listOf("remux" to true), page.reports.toList())
        assertEquals(emptyList(), page.picked.toList())
    }

    @Test
    fun `a long release name stays on two lines until held, then shows whole`() = runUiTest(320, 800) {
        showPage(FormFactor.Phone)
        val name = onNodeWithText(remux.releaseTitle, useUnmergedTree = true)
        val short = name.getBoundsInRoot().let { it.bottom - it.top }
        name.performTouchInput { longClick() }
        waitForIdle()
        val whole = onNodeWithText(remux.releaseTitle, useUnmergedTree = true).getBoundsInRoot().let { it.bottom - it.top }
        assertTrue(short < 48.dp, "release name took $short before holding")
        assertTrue(whole > short * 1.4f, "release name grew from $short to only $whole")
    }

    @Test
    fun `a touch on a phone row and OK on a focused tv row both pick that stream`() {
        runUiTest(412, 900) {
            val page = showPage(FormFactor.Phone)
            onNodeWithText(web.releaseTitle).performClick()
            waitForIdle()
            assertEquals(listOf("web"), page.picked)
        }
        runUiTest(1280, 720) {
            val page = showPage(FormFactor.TV)
            onNode(isFocused() and hasText(remux.releaseTitle)).assertExists("the best stream did not take focus")
            runOnIdle { page.focus.moveFocus(FocusDirection.Down) }
            waitForIdle()
            onNode(isFocused() and hasText(web.releaseTitle)).assertExists("DOWN did not reach the next stream")
            press(Key.Enter)
            assertEquals(listOf("web"), page.picked)
        }
    }
}
