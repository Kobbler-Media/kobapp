package dev.kobbler.app.ui.detail

import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.sun.net.httpserver.HttpServer
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.DiscoverDetail
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.Movie
import dev.kobbler.app.data.TvShow
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.BackdropArtTag
import io.ktor.client.HttpClient
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class TitleHeroTest {

    private val api = KobblerApi(HttpClient(), "http://127.0.0.1:1", "token", canWant = false)
    private val png = ByteArrayOutputStream().also { ImageIO.write(BufferedImage(40, 10, BufferedImage.TYPE_INT_ARGB), "png", it) }.toByteArray()

    private fun pages(logo: String, backdrop: Boolean, test: DesktopComposeUiTest.(String) -> Unit) {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/art") { it.sendResponseHeaders(200, png.size.toLong()); it.responseBody.use { out -> out.write(png) } }
            createContext("/missing") { it.sendResponseHeaders(404, -1); it.close() }
            start()
        }
        val base = "http://127.0.0.1:${server.address.port}"
        val art = "$base/art/backdrop.png".takeIf { backdrop }
        try {
            for ((formFactor, width, height) in listOf(Triple(FormFactor.Phone, 412, 900), Triple(FormFactor.Desktop, 1280, 900), Triple(FormFactor.TV, 960, 540))) {
                for (kind in listOf("movie", "show")) runUiTest(width = width, height = height) {
                    setContent {
                        KobappTheme(formFactor = formFactor) {
                            if (kind == "movie") {
                                MovieDetailScreen(
                                    movie = Movie(id = "m1", title = "Raw", year = 2017, posterUrl = "", backdropUrl = art, logoUrl = base + logo),
                                    api = api, formFactor = formFactor, onBack = {}, onPlay = {}, onWatchedChanged = {},
                                )
                            } else {
                                TvShowDetailScreen(
                                    show = TvShow(id = "s1", title = "Raw", year = 2017, posterUrl = "", backdropUrl = art, logoUrl = base + logo),
                                    formFactor = formFactor, onBack = {}, onPlayEpisode = { _, _, _ -> },
                                )
                            }
                        }
                    }
                    waitForIdle()
                    test("$kind on $formFactor")
                }
            }
        } finally {
            server.stop(0)
        }
    }

    private fun DesktopComposeUiTest.texts(text: String) = onAllNodesWithText(text).fetchSemanticsNodes().size

    @Test
    fun `over a backdrop the logo is the title, the year joins the facts and the poster goes`() =
        pages("/art/logo.png", backdrop = true) { page ->
            waitUntil("$page: the logo shows", UiTimeoutMs) { onAllNodesWithContentDescription("Raw").fetchSemanticsNodes().isNotEmpty() }
            assertEquals(1, texts("2017"), page)
            assertEquals(0, texts("Raw 2017"), page)
            assertEquals(0, onAllNodesWithTag(DetailPosterTag).fetchSemanticsNodes().size, page)
        }

    @Test
    fun `the picture is as wide and as tall as the web draws it, flush with the top right corner`() =
        pages("/art/logo.png", backdrop = true) { page ->
            waitUntil("$page: the picture shows", UiTimeoutMs) { onAllNodesWithTag(BackdropArtTag).fetchSemanticsNodes().isNotEmpty() }
            val art = onAllNodesWithTag(BackdropArtTag).onFirst().getUnclippedBoundsInRoot()
            val screen = onRoot().getUnclippedBoundsInRoot()
            assertEquals(screen.right, art.right, page)
            val width = if ("Phone" in page) screen.width else screen.width.coerceAtMost(maxOf(screen.width * 0.72f, if ("TV" in page) 600.dp else 900.dp))
            assertEquals(width.value, art.width.value, 1f, page)
            assertEquals(0f, art.top.value, 1f, page)
            if ("Phone" in page) assertEquals(screen.width.value * 0.64f, art.height.value, 1f, page)
        }

    @Test
    fun `on a phone the logo starts where the web has it, at its own height`() =
        pages("/art/logo.png", backdrop = true) { page ->
            if ("Phone" !in page) return@pages
            waitUntil("$page: the logo shows", UiTimeoutMs) { onAllNodesWithContentDescription("Raw").fetchSemanticsNodes().isNotEmpty() }
            waitUntil("$page: 4 to 1", UiTimeoutMs) { onNodeWithContentDescription("Raw").getUnclippedBoundsInRoot().let { kotlin.math.abs(it.width / it.height - 4f) < 0.1f } }
            assertEquals(412 * 0.46f, onNodeWithContentDescription("Raw").getUnclippedBoundsInRoot().top.value, 1f, page)
        }

    @Test
    fun `a logo that will not load gives way to the name`() =
        pages("/missing/logo.png", backdrop = true) { page ->
            waitUntil("$page: the name shows", UiTimeoutMs) { texts("Raw") == 1 }
            assertEquals(1, texts("2017"), page)
        }

    @Test
    fun `a title found in Discover brings its logo to the same page`() {
        val found = DiscoverDetail(
            mediaType = "tv", provider = "tmdb", title = "Raw", year = 2017, description = null, posterUrl = "", backdropUrl = null,
            genres = emptyList(), rating = null, cast = emptyList(), network = null, runtime = null, authors = emptyList(),
            libraryId = null, wantStatus = null, isInLibrary = false, identifiers = emptyMap(), providerId = "42", logoUrl = "/logo.png",
        )
        assertEquals(listOf<String?>("/logo.png", "/logo.png"), listOf(found.asMovie().logoUrl, found.asTvShow(emptyMap()).logoUrl))
    }

    @Test
    fun `without a backdrop the poster stays`() =
        pages("/art/logo.png", backdrop = false) { page ->
            assertEquals(1, onAllNodesWithTag(DetailPosterTag).fetchSemanticsNodes().size, page)
        }
}
