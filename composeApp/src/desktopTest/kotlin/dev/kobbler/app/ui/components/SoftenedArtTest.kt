package dev.kobbler.app.ui.components

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import coil3.compose.AsyncImage
import com.sun.net.httpserver.HttpServer
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class SoftenedArtTest {

    private val stripes = ByteArrayOutputStream().also {
        val image = BufferedImage(320, 320, BufferedImage.TYPE_INT_RGB)
        for (x in 0 until 320) for (y in 0 until 320) image.setRGB(x, y, (if (x / 8 % 2 == 0) Color.WHITE else Color.BLACK).rgb)
        ImageIO.write(image, "png", it)
    }.toByteArray()

    @Test
    fun `a cover already shown sharp still makes a soft backdrop`() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { it.sendResponseHeaders(200, stripes.size.toLong()); it.responseBody.use { out -> out.write(stripes) } }
            start()
        }
        val url = "http://127.0.0.1:${server.address.port}/cover.png"
        try {
            runUiTest(width = 320, height = 320) {
                var sharpLoaded by mutableStateOf(false)
                var soft by mutableStateOf(false)
                setContent {
                    KobappTheme(formFactor = FormFactor.Desktop) {
                        if (soft) ArtCrossfade(Art(url, softened = true, px = 12), Modifier.fillMaxSize())
                        else AsyncImage(url, null, Modifier.fillMaxSize(), onSuccess = { sharpLoaded = true })
                    }
                }
                fun sharpestEdge(): Float = onRoot().captureToImage().toPixelMap().let { map -> (40 until 280).maxOf { abs(map[it + 1, 160].red - map[it, 160].red) } }
                waitUntil("the cover", UiTimeoutMs) { sharpLoaded && sharpestEdge() > 0.9f }
                soft = true
                waitUntil("the backdrop", UiTimeoutMs) { onRoot().captureToImage().toPixelMap()[160, 160].red > 0.1f }
                mainClock.advanceTimeBy(1_000)
                waitForIdle()
                assertTrue(sharpestEdge() < 0.2f, "the stripes still show: ${sharpestEdge()}")
            }
        } finally {
            server.stop(0)
        }
    }
}
