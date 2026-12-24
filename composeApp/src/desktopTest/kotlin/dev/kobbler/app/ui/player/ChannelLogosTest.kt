package dev.kobbler.app.ui.player

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.IptvChannel
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.app.ui.dashboard.livetv.GuideShow
import dev.kobbler.app.ui.dashboard.livetv.guideCells
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes

/** The player's channel logos are as readable as the guide's. */
@OptIn(ExperimentalTestApi::class)
class ChannelLogosTest {

    private val now = Clock.System.now()
    private val logo = File.createTempFile("logo", ".png").apply {
        deleteOnExit()
        ImageIO.write(BufferedImage(300, 100, BufferedImage.TYPE_INT_ARGB), "png", this)
    }.toURI().toString()
    private val column = (18..22).map { n ->
        PlayerChannel("c$n", "Channel $n", "$n", logo, guideCells(listOf(GuideShow("s$n", "Show $n", now - 20.minutes, now + 51.minutes))))
    }
    private val least = mapOf(FormFactor.Phone to DpSize(50.dp, 32.dp), FormFactor.TV to DpSize(68.dp, 32.dp), FormFactor.Desktop to DpSize(68.dp, 32.dp))

    @AfterTest
    fun forget() = DataCache.clear()

    private fun watching(formFactor: FormFactor, tweak: GlobalPlayerState.() -> Unit = {}, test: ComposeUiTest.() -> Unit) {
        DataCache.clear()
        val state = sceneState(Scene.Tuner)
        DataCache.put("livetv-rail", column)
        state.live.tuned(column[0])
        state.live.tuned(column[2])
        state.tweak()
        StubServer(SceneRoutes).use { stub ->
            runUiTest(width = 960, height = 540) {
                setContent { ScenePlayer(Scene.Tuner, state, stub.url, formFactor) }
                waitForIdle()
                test()
            }
        }
    }

    private fun ComposeUiTest.logos(name: String) = onAllNodes(
        SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Image), useUnmergedTree = true,
    ).fetchSemanticsNodes().filter { node -> node.config.getOrElse(SemanticsProperties.ContentDescription) { emptyList() }.any { it.startsWith(name) } }

    private fun ComposeUiTest.assertReadable(where: String, formFactor: FormFactor, name: String, atLeast: Int) {
        waitUntil(timeoutMillis = UiTimeoutMs) { logos(name).size >= atLeast }
        val floor = least.getValue(formFactor)
        val sizes = logos(name).map { node -> with(node.layoutInfo.density) { DpSize(node.size.width.toDp(), node.size.height.toDp()) } }
        assertTrue(sizes.count { it.width >= floor.width && it.height >= floor.height } >= atLeast, "$formFactor $where: the logos are $sizes")
    }

    @Test
    fun `logos in the list and beside it`() {
        for (formFactor in FormFactor.entries) watching(formFactor) {
            revealControls(formFactor)
            onNodeWithContentDescription("Channels").performClick()
            mainClock.advanceTimeBy(500)
            waitForIdle()
            assertReadable("list", formFactor, "Channel", atLeast = column.size + 1)
        }
    }

    @Test
    fun `the logo of a channel on its way in`() {
        for (formFactor in FormFactor.entries) watching(formFactor, { isStarting = true; live.tuned(column[1]) }) {
            assertReadable("changing", formFactor, "Channel 19", atLeast = 1)
        }
    }

    @Test
    fun `logos in the preview`() {
        for (formFactor in listOf(FormFactor.TV, FormFactor.Desktop)) watching(formFactor) {
            mainClock.advanceTimeBy(5_500)
            waitForIdle()
            mainClock.autoAdvance = false
            onRoot().performKeyInput { pressKey(Key.DirectionUp) }
            mainClock.advanceTimeBy(100)
            waitForIdle()
            assertReadable("preview", formFactor, "Channel 19", atLeast = 1)
        }
    }

    @Test
    fun `an iptv channel goes by its name, as on its own page`() {
        val channel = IptvChannel("i1", "UK: SKY NEWS", logo, null, null, null).forPlayer(emptyList())
        assertEquals(null, channel.logoUrl)
        val state = sceneState(Scene.Iptv).apply { posterUrl = logo }
        StubServer(SceneRoutes).use { stub ->
            runUiTest(width = 960, height = 540) {
                setContent { ScenePlayer(Scene.Iptv, state, stub.url, FormFactor.TV) }
                waitForIdle()
                revealControls(FormFactor.TV)
                assertEquals(0, logos("Channel 20").size)
            }
        }
    }
}
