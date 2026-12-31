package dev.kobbler.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import com.sun.net.httpserver.HttpServer
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class WideCardLogoTest {

    @Test
    fun `a logo stands in for the name until it fails to load`() {
        val png = ByteArrayOutputStream().also { ImageIO.write(BufferedImage(40, 12, BufferedImage.TYPE_INT_ARGB), "png", it) }.toByteArray()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/logo.png") { ex -> ex.sendResponseHeaders(200, png.size.toLong()); ex.responseBody.use { it.write(png) } }
            createContext("/gone.png") { ex -> ex.sendResponseHeaders(404, -1); ex.close() }
            start()
        }
        val base = "http://127.0.0.1:${server.address.port}"
        try {
            runUiTest {
                setContent {
                    KobappTheme {
                        Column {
                            WideCard(title = "Named", subtitle = null, imageUrl = "", logoUrl = null, progress = 0f)
                            WideCard(title = "Drawn", subtitle = null, imageUrl = "", logoUrl = "$base/logo.png", progress = 0f)
                            WideCard(title = "Broken", subtitle = null, imageUrl = "", logoUrl = "$base/gone.png", progress = 0f)
                        }
                    }
                }
                waitUntil("the name of the broken logo", UiTimeoutMs) { onAllNodesWithText("Broken").fetchSemanticsNodes().isNotEmpty() }
                assertTrue(onAllNodesWithText("Named").fetchSemanticsNodes().isNotEmpty())
                assertTrue(onAllNodesWithText("Drawn").fetchSemanticsNodes().isEmpty())
                assertTrue(onAllNodesWithContentDescription("Drawn").fetchSemanticsNodes().isNotEmpty())
            }
        } finally {
            server.stop(0)
        }
    }
}
