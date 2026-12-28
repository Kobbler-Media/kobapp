package dev.kobbler.app.ui.reader

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import dev.kobbler.app.data.Book
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.platform.ZipArchive
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A comic is read, and its controls reached and left, with nothing but keys. */
@OptIn(ExperimentalTestApi::class)
class ComicRemoteTest {

    private class Rig {
        var backs = 0
    }

    private fun comic(formFactor: FormFactor, pages: Int = 9, test: ComposeUiTest.(Rig) -> Unit) = runUiTest(width = 960, height = 540) {
        val rig = Rig()
        val names = (1..pages).map { "p$it.png" }
        val source = ComicSource(ZipArchive(cbz(names)), names)
        setContent {
            KobappTheme(formFactor = formFactor) {
                ComicPager(Book(id = "c", title = "Comic", author = "A", coverUrl = ""), source, onBack = { rig.backs++ })
            }
        }
        waitForIdle()
        mainClock.advanceTimeBy(5_000)
        waitForIdle()
        test(rig)
    }

    private fun cbz(names: List<String>): ByteArray {
        val page = ByteArrayOutputStream().also { ImageIO.write(BufferedImage(20, 30, BufferedImage.TYPE_INT_RGB), "png", it) }.toByteArray()
        return ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { zip ->
                for (name in names) {
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(page)
                }
            }
        }.toByteArray()
    }

    private val keyboards = listOf(FormFactor.TV, FormFactor.Desktop)

    private fun ComposeUiTest.pressAll(keys: List<Key>) = keys.forEach {
        // The back button's label is a window of its own, which takes no keys.
        onAllNodes(isRoot()).onFirst().performKeyInput { pressKey(it) }
        mainClock.advanceTimeBy(500)
        waitForIdle()
    }

    private fun ComposeUiTest.isOn(description: String) =
        onAllNodes(isFocused() and hasContentDescription(description)).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun `keys turn the pages`() {
        val cases = listOf(
            listOf(Key.DirectionRight) to 2,
            listOf(Key.PageDown, Key.Spacebar, Key.DirectionRight) to 4,
            listOf(Key.DirectionRight, Key.DirectionRight, Key.DirectionLeft) to 2,
            listOf(Key.DirectionRight, Key.DirectionRight, Key.PageUp) to 2,
            List(5) { Key.DirectionDown } to 2,
            List(5) { Key.DirectionDown } + List(5) { Key.DirectionUp } to 1,
        )
        for (formFactor in keyboards) for ((keys, page) in cases) comic(formFactor) {
            pressAll(keys)
            assertTrue(!isShown("/ 9"), "$formFactor: turning a page brought up the controls")
            pressAll(listOf(Key.Enter))
            assertTrue(isShown("$page / 9"), "$formFactor $keys did not end on page $page")
        }
    }

    @Test
    fun `OK brings up the controls on the page being read, a thumbnail jumps, and back puts them away first`() {
        for (formFactor in keyboards) comic(formFactor) { rig ->
            pressAll(listOf(Key.DirectionRight, Key.DirectionRight, Key.Enter))
            assertTrue(isOn("Page 3"), "$formFactor: the controls did not open on page 3")
            pressAll(listOf(Key.DirectionRight, Key.DirectionRight, Key.Enter))
            assertTrue(isShown("5 / 9"), "$formFactor: the thumbnail did not jump")
            pressAll(listOf(Key.DirectionUp))
            assertTrue(isOn("Back"), "$formFactor: UP did not reach the back button")
            pressAll(listOf(Key.DirectionDown))
            assertTrue(isOn("Page 5"), "$formFactor: DOWN did not return to the thumbnails")
            pressAll(listOf(Key.Escape))
            assertTrue(!isShown("/ 9"), "$formFactor: back left the controls up")
            assertEquals(0, rig.backs, "$formFactor: back left the comic")
            pressAll(listOf(Key.DirectionRight, Key.Enter))
            assertTrue(isShown("6 / 9"), "$formFactor: the page keys were dead after the controls closed")
            pressAll(listOf(Key.DirectionUp, Key.Enter))
            assertEquals(1, rig.backs, "$formFactor: the back button did nothing")
        }
    }

    @Test
    fun `controls that time out give the page its keys back`() = comic(FormFactor.TV) {
        pressAll(listOf(Key.Enter))
        mainClock.advanceTimeBy(5_000)
        waitForIdle()
        assertTrue(!isShown("/ 9"), "the controls stayed up")
        pressAll(listOf(Key.DirectionRight, Key.Enter))
        assertTrue(isShown("2 / 9"), "the page keys were dead")
    }

    @Test
    fun `a comic of one page still offers its back button`() = comic(FormFactor.TV, pages = 1) { rig ->
        pressAll(listOf(Key.Enter, Key.Enter))
        assertEquals(1, rig.backs)
    }

    @Test
    fun `a tap still jumps to a thumbnail`() = comic(FormFactor.Phone) {
        onRootTap()
        onNodeWithContentDescription("Page 2").performClick()
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
        assertTrue(isShown("2 / 9"))
    }

    private fun ComposeUiTest.onRootTap() {
        onRoot().performClick()
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
    }
}
