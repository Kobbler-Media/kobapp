package dev.kobbler.app.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.Book
import dev.kobbler.app.data.Bookmark
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.TranscriptSegmentDto
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.player.audiobook.ChapterListPanel
import dev.kobbler.app.ui.player.audiobook.PanelTab
import dev.kobbler.kobfocus.FocusScopeHost
import dev.kobbler.kobfocus.FocusScopeStore
import dev.kobbler.kobfocus.LocalFocusScope
import dev.kobbler.kobfocus.arrowsMoveFocus
import io.ktor.client.HttpClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class AudiobookRemoteTest {

    private fun ComposeUiTest.settle() {
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
    }

    private fun ComposeUiTest.press(key: Key) {
        onRoot().performKeyInput { pressKey(key) }
        settle()
    }

    @Test
    fun `a bookmark can be deleted, and the next one takes its place`() = runUiTest(width = 960, height = 540) {
        var bookmarks by mutableStateOf((1..3).map { Bookmark("m$it", "b1", "Mark $it", createdAt = 0) })
        panel(PanelTab.Bookmarks, bookmarks = { bookmarks }, onDelete = { bookmarks = bookmarks - it })
        onNodeWithText("Mark 2").performSemanticsAction(SemanticsActions.RequestFocus)
        press(Key.DirectionRight)
        assertEquals(1, onAllNodes(isFocused() and hasContentDescription("Delete")).fetchSemanticsNodes().size)
        press(Key.DirectionCenter)
        assertEquals(listOf("Mark 1", "Mark 3"), bookmarks.map { it.label })
        onNodeWithText("Mark 3").assertIsFocused()
    }

    @Test
    fun `the transcript stays where the viewer is choosing`() = runUiTest(width = 960, height = 540) {
        var spoken by mutableIntStateOf(0)
        panel(PanelTab.Transcript, spoken = { spoken })
        onNodeWithText("Line 0").performSemanticsAction(SemanticsActions.RequestFocus)
        repeat(12) { press(Key.DirectionDown) }
        onNodeWithText("Line 12").assertIsFocused()
        spoken = 1
        settle()
        onNodeWithText("Line 12").assertIsFocused().assertIsDisplayed()
    }

    private fun ComposeUiTest.panel(tab: PanelTab, bookmarks: () -> List<Bookmark> = { emptyList() }, onDelete: (Bookmark) -> Unit = {}, spoken: () -> Int = { 0 }) {
        val lines = (0 until 60).map { TranscriptSegmentDto("t$it", "f1", it, it * 5.0, it * 5.0 + 5, "Line $it") }
        setContent {
            FocusScopeHost(id = "test", store = FocusScopeStore()) {
                KobappTheme(formFactor = FormFactor.TV) {
                    Box(Modifier.height(400.dp).arrowsMoveFocus()) {
                        ChapterListPanel(
                            chapters = emptyList(), transcriptSegments = lines.takeIf { tab == PanelTab.Transcript }.orEmpty(), bookmarks = bookmarks(), currentChapter = null,
                            activeSegmentIndex = spoken, activeTab = tab, onTabChange = {}, onChapterClick = {}, onSegmentClick = {}, onBookmarkClick = {}, onBookmarkDelete = onDelete,
                        )
                    }
                }
            }
        }
        settle()
    }

    @Test
    fun `the player opens on play and pause`() {
        for ((width, height) in listOf(960 to 540, 540 to 960)) runUiTest(width = width, height = height) {
            val state = listeningBook(KobblerApi(HttpClient(), "http://127.0.0.1:1", "token"), FakePlayer())
            setContent {
                FocusScopeHost(id = "test", store = FocusScopeStore()) {
                    val scope = LocalFocusScope.current
                    LaunchedEffect(Unit) { scope.focusFirst() }
                    KobappTheme(formFactor = FormFactor.TV) {
                        AudiobookPlayerContent(Book(id = "b1", title = "Treehouse", author = "Andy", coverUrl = ""), state, onBack = {}, onOpenReader = null)
                    }
                }
            }
            settle()
            val transport = hasContentDescription("Play") or hasContentDescription("Pause")
            assertEquals(1, onAllNodes(isFocused() and transport).fetchSemanticsNodes().size, "${width}x$height")
        }
    }

    @Test
    fun `an error keeps the remote to itself and gives it back`() = runUiTest(width = 960, height = 540) {
        val state = listeningBook(KobblerApi(HttpClient(), "http://127.0.0.1:1", "token"), FakePlayer())
        setContent {
            FocusScopeHost(id = "test", store = FocusScopeStore()) {
                KobappTheme(formFactor = FormFactor.TV) {
                    Box(Modifier.arrowsMoveFocus()) {
                        AudiobookPlayerContent(Book(id = "b1", title = "Treehouse", author = "Andy", coverUrl = ""), state, onBack = {}, onOpenReader = null)
                    }
                }
            }
        }
        settle()
        state.errorMessage = "gone"
        settle()
        val lead = isFocused() and hasText("Try again")
        repeat(2) { press(Key.DirectionUp) }
        assertEquals(0, onAllNodes(lead).fetchSemanticsNodes().size, "Back is out of reach")
        press(Key.DirectionDown)
        assertEquals(1, onAllNodes(lead).fetchSemanticsNodes().size, "focus left the error")
        state.errorMessage = null
        settle()
        assertTrue(onAllNodes(isFocused()).fetchSemanticsNodes().isNotEmpty(), "nothing has focus")
    }
}
