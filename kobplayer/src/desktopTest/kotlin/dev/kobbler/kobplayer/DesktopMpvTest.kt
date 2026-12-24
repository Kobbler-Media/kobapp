package dev.kobbler.kobplayer

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.zip.GZIPInputStream
import kotlin.test.AfterTest
import kotlin.test.assertEquals
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class DesktopMpvTest {

    private val servers = mutableListOf<HttpServer>()

    @AfterTest
    fun stopServers() = servers.forEach { it.stop(0) }

    private fun servedWithRanges(bytes: ByteArray, name: String): String {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val range = exchange.requestHeaders.getFirst("Range")?.removePrefix("bytes=")?.split('-')
            val from = range?.getOrNull(0)?.toIntOrNull() ?: 0
            val to = range?.getOrNull(1)?.toIntOrNull()?.coerceAtMost(bytes.size - 1) ?: (bytes.size - 1)
            exchange.responseHeaders.add("Accept-Ranges", "bytes")
            if (range != null) exchange.responseHeaders.add("Content-Range", "bytes $from-$to/${bytes.size}")
            exchange.sendResponseHeaders(if (range != null) 206 else 200, (to - from + 1).toLong())
            runCatching { exchange.responseBody.use { it.write(bytes, from, to - from + 1) } }
        }
        server.start()
        servers += server
        return "http://127.0.0.1:${server.address.port}/$name"
    }

    // As the tuner hands out a channel: at its own pace, with no length and no seeking.
    private fun servedLive(name: String): String {
        val bytes = object {}.javaClass.getResourceAsStream("/$name")!!.readBytes()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.executor = java.util.concurrent.Executors.newCachedThreadPool()
        server.createContext("/") { exchange ->
            exchange.sendResponseHeaders(200, 0)
            runCatching {
                exchange.responseBody.use { body ->
                    val perTick = bytes.size / 200
                    for (at in bytes.indices step perTick) {
                        body.write(bytes, at, minOf(perTick, bytes.size - at))
                        body.flush()
                        Thread.sleep(100)
                    }
                }
            }
        }
        server.start()
        servers += server
        return "http://127.0.0.1:${server.address.port}/$name"
    }

    // Every change reaches the media session, which republishes to the system and Bluetooth.
    @Test
    fun aChannelsGrowingLengthIsPublishedInSteps() = withMpvPlayer { player ->
        player.load(MediaSource.Url(servedLive("noise_176x100_20s.ts"), live = true))
        player.currentMs.await("under way") { it > 500 }
        val lengths = mutableListOf<Long>()
        kotlinx.coroutines.withTimeoutOrNull(4_000) { player.durationMs.collect { lengths += it } }
        assertTrue(lengths.size <= 8, "${lengths.size} lengths published in 4s: $lengths")
    }

    // The raw image, as the server hands it to players that read discs: no remux.
    @Test
    fun aDiscImageOverHttpPlaysTheNamedPlaylist() = withMpvPlayer { player ->
        val iso = GZIPInputStream(object {}.javaClass.getResourceAsStream("/bluray_main.iso.gz")!!).use { it.readBytes() }
        player.load(MediaSource.Url(servedWithRanges(iso, "main.iso"), disc = DiscStart.Title(800)))
        player.durationMs.await("the film's length") { it > 0 }
        assertTrue(player.durationMs.value in 180_000..182_000, "duration ${player.durationMs.value}")
        player.currentMs.await("under way") { it > 300 }
    }

    @Test
    fun mpvRendersIntoTexturesTheUiDraws() = withMpvPlayer { player ->
        player.load(MediaSource.Url(resourceUrl("red_176x100_sar4-3.mkv")))
        player.state.await("playing") { it == PlayerState.PLAYING }
        player.videoSize.await("display size") { it == 234 to 100 }
        assertPaintsRed(assertNotNull(awaitFrame(player.video!!), "mpv never produced a frame"), "mpv")
    }

    // As VLC: VA-API on the GPU the UI renders on, pictures imported as GL textures.
    @Test
    fun decodesOnTheGpuTheUiRendersWith() {
        vaapiRenderNode() ?: return
        withMpvPlayer(PlayerConfig(engine = PlayerEngine.Mpv)) { player ->
            player.load(MediaSource.Url(resourceUrl("red_176x100_sar4-3.mkv")))
            assertPaintsRed(assertNotNull(awaitFrame(player.video!!)), "mpv on VA-API")
            val mpv = DesktopMpvClient((player.native as NativePlayer.Mpv).player as java.lang.foreign.MemorySegment)
            assertEquals("vaapi", mpv.getString("hwdec-current"))
        }
    }

    @Test
    fun keepsThePictureUpright() = withMpvPlayer { player ->
        player.load(MediaSource.Url(resourceUrl("red_over_blue_176x100.mkv")))
        val frame = assertNotNull(awaitFrame(player.video!!))
        assertTrue(frame.isRed(frame.width / 2, frame.height / 4), "top is #%08x".format(frame.getColor(frame.width / 2, frame.height / 4)))
        assertTrue(frame.isBlue(frame.width / 2, frame.height * 3 / 4), "bottom is #%08x".format(frame.getColor(frame.width / 2, frame.height * 3 / 4)))
    }

    @Test
    fun rendersAtTheSizeTheUiShowsThePictureAt() = withMpvPlayer { player ->
        player.video!!.reportSize(300, 200)
        player.load(MediaSource.Url(resourceUrl("red_176x100_sar4-3.mkv")))
        assertPaintsRed(assertNotNull(awaitFrame(player.video!!) { it.width == 300 && it.height == 200 }, "no 300×200 frame"), "300×200")
    }

    @Test
    fun pausesSeeksAndResumes() = withMpvPlayer { player ->
        player.load(MediaSource.Url(resourceUrl("noise_176x100_20s.mkv")))
        player.state.await("playing") { it == PlayerState.PLAYING }
        player.pause()
        player.state.await("paused") { it == PlayerState.PAUSED }
        player.seekTo(10.seconds.inWholeMilliseconds)
        player.currentMs.await("seeked") { it in 9_500L..11_000L }
        player.play()
        player.currentMs.await("advancing past the seek") { it > 11_000L }
    }

    // The app preloads silently and plays as soon as it can, often before mpv has started the file.
    @Test
    fun aPlayRightAfterAPreloadedLoadPlays() = withMpvPlayer { player ->
        repeat(5) {
            player.setPreloading(true)
            player.load(MediaSource.Url(resourceUrl("noise_176x100_20s.mkv")))
            player.setPreloading(false)
            player.play()
            player.state.await("playing after preload $it") { it == PlayerState.PLAYING }
            val at = player.currentMs.value
            player.currentMs.await("advancing after preload $it") { it > at + 500 }
        }
    }

    @Test
    fun playsAudioOnlyWithoutAVideoSink() = withMpvPlayer(PlayerConfig(audioOnly = true, engine = PlayerEngine.Mpv)) { player ->
        assertTrue(player.video == null)
        player.load(MediaSource.Url(resourceUrl("silence_20s.opus")))
        player.currentMs.await("advancing") { it > 500L }
    }
}
