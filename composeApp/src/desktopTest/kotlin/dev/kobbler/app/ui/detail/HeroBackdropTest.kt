package dev.kobbler.app.ui.detail

import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.unit.dp
import com.sun.net.httpserver.HttpServer
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.Book
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.Movie
import dev.kobbler.app.data.TvShow
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.BackdropArtTag
import io.ktor.client.HttpClient
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class HeroBackdropTest {

    private val art = Color(200, 110, 60)
    private val png = ByteArrayOutputStream().also {
        val image = BufferedImage(160, 90, BufferedImage.TYPE_INT_RGB)
        image.createGraphics().apply { color = art; fillRect(0, 0, 160, 90) }
        ImageIO.write(image, "png", it)
    }.toByteArray()
    private val api = KobblerApi(HttpClient(), "http://127.0.0.1:1", "token")
    private val words = "Something to read about it. ".repeat(60)

    private val sizes = listOf(Triple(FormFactor.Phone, 412, 900), Triple(FormFactor.Desktop, 1440, 900), Triple(FormFactor.TV, 960, 540))

    private fun pages(kinds: List<String>, tall: Float = 1f, test: DesktopComposeUiTest.(FormFactor, String) -> Unit) {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { it.sendResponseHeaders(200, png.size.toLong()); it.responseBody.use { out -> out.write(png) } }
            start()
        }
        val url = "http://127.0.0.1:${server.address.port}/art.png"
        try {
            for ((formFactor, width, height) in sizes) for (kind in kinds) runUiTest(width = width, height = (height * tall).toInt()) {
                setContent {
                    KobappTheme(formFactor = formFactor) {
                        when (kind) {
                            "film" -> MovieDetailScreen(
                                movie = Movie(id = "m1", title = "Raw", year = 2017, posterUrl = "", backdropUrl = url, synopsis = words),
                                api = api, formFactor = formFactor, onBack = {}, onPlay = {}, onWatchedChanged = {},
                            )
                            "show" -> TvShowDetailScreen(
                                show = TvShow(id = "s1", title = "Raw", year = 2017, posterUrl = "", backdropUrl = url, synopsis = words),
                                formFactor = formFactor, onBack = {}, onPlayEpisode = { _, _, _ -> },
                            )
                            else -> BookDetailScreen(
                                book = Book(id = "b1", title = "Raw", author = "A", coverUrl = url, description = words.repeat(4)),
                                api = api, formFactor = formFactor, onBack = {}, onRead = {}, onListen = {},
                            )
                        }
                    }
                }
                waitUntil("$kind on $formFactor: the picture", UiTimeoutMs) { onAllNodesWithTag(BackdropArtTag).fetchSemanticsNodes().isNotEmpty() }
                waitForIdle()
                mainClock.advanceTimeBy(2_000)
                waitForIdle()
                test(formFactor, "$kind on $formFactor")
            }
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `the page beside the picture is as light as the web's`() = pages(listOf("film")) { formFactor, page ->
        if (formFactor != FormFactor.Desktop) return@pages
        val pixel = onRoot().captureToImage().toPixelMap()[4, 20]
        val tint = listOf(art.red, art.green, art.blue).zip(listOf(36, 33, 27)) { a, base -> a * 0.45f + base * 0.55f }
        val off = listOf(pixel.red, pixel.green, pixel.blue).zip(tint) { at, want -> abs(at * 255 - want) }
        assertTrue(off.all { it < 12f }, "$page: $pixel, not $tint")
    }

    @Test
    fun `the colour runs out without bands`() = pages(listOf("film")) { formFactor, page ->
        if (formFactor == FormFactor.TV) return@pages
        val image = onRoot().captureToImage().toPixelMap()
        val x = (image.width - 40) until (image.width - 8)
        val rows = (image.height - 220 until image.height).map { y -> x.map { image[it, y] } }
        val flat = rows.count { it.toSet().size == 1 }
        assertTrue(flat < rows.size / 2, "$page: $flat of ${rows.size} rows are one flat colour")
    }

    @Test
    fun `the picture goes up with the page`() = pages(listOf("film", "show", "book"), tall = 0.4f) { _, page ->
        val title = { onAllNodesWithText("Raw").onFirst().getUnclippedBoundsInRoot().top }
        val picture = { onAllNodesWithTag(BackdropArtTag).onFirst().getUnclippedBoundsInRoot().top }
        val (titleAt, pictureAt) = title() to picture()
        onRoot().performMouseInput { moveTo(center); scroll(2f) }
        waitForIdle()
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
        val moved = titleAt - title()
        assertTrue(moved > 20.dp, "$page: scrolled by only $moved")
        assertEquals(moved.value.roundToInt(), (pictureAt - picture()).value.roundToInt(), page)
    }
}
