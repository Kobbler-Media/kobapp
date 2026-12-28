package dev.kobbler.kobplayer

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopPlaybackTest {

    @Test
    fun `lists a title's chapters with their names and times`() = withPlayer { player ->
        player.load(MediaSource.Url(resourceUrl("red_176x100_chapters.mkv")))
        val chapters = player.chapters.await("chapters listed") { it.isNotEmpty() }
        // VLC's Matroska demuxer leads each name with a '+' per nesting level and a space.
        assertEquals(listOf(Chapter(" Opening", 0, 4_000), Chapter(" Rest", 4_000, 6_000)), chapters)
        player.setChapter(chapters[1])
        player.currentMs.await("playing from the second chapter") { it in 4_000..6_000 }
    }

    @Test
    fun `a screenshot lands where it was asked for`() = withPlayer { player ->
        val shot = File(kotlin.io.path.createTempDirectory("kobplayer").toFile(), "shots/frame.png")
        player.load(MediaSource.Url(resourceUrl("red_176x100_sar4-3.mkv")))
        player.currentMs.await("under way") { it > 300 }
        player.takeScreenshot(shot.path)
        withTimeout(5_000) { while (!shot.isFile || shot.length() == 0L) delay(50) }
        assertTrue(shot.readBytes().take(4) == listOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte()), "not a PNG")
        shot.parentFile.parentFile.deleteRecursively()
    }

    @Test
    fun `reports times in milliseconds`() = withPlayer { player ->
        player.load(MediaSource.Url(resourceUrl("red_176x100_sar4-3.mkv")))
        player.durationMs.await("duration") { it > 0 }
        assertTrue(player.durationMs.value in 2_900..3_100, "duration ${player.durationMs.value}")
        player.currentMs.await("position past 500 ms") { it > 500 }
        assertTrue(player.currentMs.value < 3_100, "position ${player.currentMs.value}")
    }

    @Test
    fun `settles into playing with a full buffer`() = withPlayer { player ->
        player.load(MediaSource.Url(resourceUrl("red_176x100_sar4-3.mkv")))
        player.currentMs.await("well under way") { it > 600 }
        assertEquals(PlayerState.PLAYING, player.state.value)
        assertEquals(1f, player.bufferPercent.value)
        assertEquals(false, player.isBuffering.value)
    }

    /**
     * `sub-language=none` only declines VLC's own language pick: a track the file flags
     * default is still switched on by the demuxer, so a release with a default SDH track
     * opened with subtitles showing although none were asked for.
     */
    @Test
    fun `subtitles asked off stay off when the file flags a track default`() = withPlayer { player ->
        player.load(MediaSource.Url(resourceUrl("red_176x100_default_subtitle.mkv"), subtitlesOff = true))
        player.state.await("playing") { it == PlayerState.PLAYING }
        player.subtitleTracks.await("subtitle track listed") { it.isNotEmpty() }
        player.currentMs.await("under way") { it > 1_500 }
        assertNull(player.selectedSubtitleTrack.value)
    }

    /**
     * A seek while paused re-buffers and moves the clock, and neither means playback
     * resumed. Reporting it as playing turned the next play press into a pause.
     */
    @Test
    fun `a seek while paused stays paused and play resumes from there`() = withPlayer { player ->
        player.load(MediaSource.Url(resourceUrl("red_176x100_subtitled.mkv")))
        player.state.await("playing") { it == PlayerState.PLAYING }
        player.currentMs.await("under way") { it > 500 }
        player.pause()
        player.state.await("paused") { it == PlayerState.PAUSED }

        player.seekTo(6_000)
        delay(1_500)
        assertEquals(PlayerState.PAUSED, player.state.value, "after seeking while paused")
        val parkedAt = player.currentMs.value

        player.togglePlayPause()
        player.state.await("playing again") { it == PlayerState.PLAYING }
        val resumedTo = player.currentMs.await("clock moving on from the seek") { it > parkedAt + 500 }
        assertTrue(resumedTo in 6_000..9_500, "resumed to $resumedTo")
    }

    @Test
    fun `resumes on the title's own clock`() = withPlayer { player ->
        player.load(MediaSource.Url(resourceUrl("red_176x100_subtitled.mkv"), startTimeSec = 5))
        player.state.await("playing") { it == PlayerState.PLAYING }
        val at = player.currentMs.await("position playing on from the resume point") { it > 5_300 }
        assertTrue(at < 9_000, "position $at")
        assertTrue(player.durationMs.value in 9_900..10_100, "duration ${player.durationMs.value}")
    }

    @Test
    fun `the open-time position is not reported as the decoder's own until it is`() = withPlayer { player ->
        player.load(MediaSource.Url(resourceUrl("red_176x100_sar4-3.mkv")))
        player.positionReported.await("first title reported") { it }
        player.load(MediaSource.Url(resourceUrl("red_176x100_subtitled.mkv"), startTimeSec = 5))
        assertEquals(5_000, player.currentMs.value)
        assertEquals(false, player.positionReported.value, "the asked-for start passed off as a report")
        player.positionReported.await("decoder clock") { it }
        assertTrue(player.currentMs.value in 4_000..9_000, "position ${player.currentMs.value}")
        player.stop()
        assertEquals(false, player.positionReported.value, "a stopped player still claims a clock")
    }

    @Test
    fun `a title's first picture is reported, and a new load forgets the last one's`() = withPlayer { player ->
        player.load(MediaSource.Url(resourceUrl("red_176x100_sar4-3.mkv")))
        player.pictureShown.await("first title's picture") { it }
        player.load(MediaSource.Url(resourceUrl("red_176x100_subtitled.mkv"), startTimeSec = 5))
        assertEquals(false, player.pictureShown.value, "the last title's picture counted for this one")
        player.pictureShown.await("this title's picture") { it }
        player.stop()
        assertEquals(false, player.pictureShown.value, "a stopped player still claims a picture")
    }

    // How the app starts every title, Up Next included: load at the resume point, pause at
    // once, play when ready.
    @Test
    fun `resumes a title paused while it opens`() = listOf(
        { resourceUrl("red_176x100_subtitled.mkv") },
        { served("red_176x100_subtitled.mkv") },
    ).forEach { url -> listOf(false, true).forEach { replacing ->
        withPlayer { player ->
            if (replacing) {
                player.load(MediaSource.Url(resourceUrl("red_176x100_sar4-3.mkv")))
                player.currentMs.await("first title under way") { it > 300 }
            }
            player.load(MediaSource.Url(url(), startTimeSec = 5))
            player.pause()
            delay(1_000)
            player.play()
            player.state.await("playing") { it == PlayerState.PLAYING }
            delay(1_500)
            val at = player.currentMs.value
            assertTrue(at in 5_000..9_000, "position $at on ${player.state.value}, replacing $replacing")
        }
    } }

    @Test
    fun `pauses a title that is playing`() = withPlayer { player ->
        player.load(MediaSource.Url(served("red_176x100_subtitled.mkv")))
        player.currentMs.await("well under way") { it > 600 }
        player.pause()
        player.state.await("paused") { it == PlayerState.PAUSED }
        val held = player.currentMs.value
        delay(1_000)
        assertTrue(player.currentMs.value - held < 300, "advanced from $held to ${player.currentMs.value}")
    }

    @Test
    fun `finishes when the title runs out`() = withPlayer { player ->
        player.load(MediaSource.Url(resourceUrl("red_176x100_sar4-3.mkv")))
        player.state.await("finished") { it == PlayerState.FINISHED }
    }

    @Test
    fun `a stop is not an end`() = withPlayer { player ->
        player.load(MediaSource.Url(resourceUrl("red_176x100_subtitled.mkv")))
        player.state.await("playing") { it == PlayerState.PLAYING }
        player.stop()
        delay(1_000)
        assertEquals(PlayerState.IDLE, player.state.value)
    }

    // libVLC keeps the stopped title as its media, and its play() starts it again: a stray play
    // after a stop reopened a session the app had already closed.
    @Test
    fun `a play after a stop starts nothing`() = withPlayer { player ->
        player.load(MediaSource.Url(resourceUrl("red_176x100_subtitled.mkv")))
        player.state.await("playing") { it == PlayerState.PLAYING }
        player.stop()
        player.play()
        delay(1_500)
        assertEquals(PlayerState.IDLE, player.state.value)
        assertEquals(0L, player.currentMs.value)
    }

    // An input libVLC 4 is told to pause before it can is stopped instead, and a stream over
    // HTTP only becomes pausable once it is open.
    @Test
    fun `a preloaded title waits paused and then plays`() = listOf(
        { resourceUrl("red_176x100_subtitled.mkv") },
        { served("red_176x100_subtitled.mkv") },
    ).forEach { url -> preloads(url()) }

    private fun served(resource: String): String {
        val file = File(javaClass.getResource("/$resource")!!.toURI())
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            Thread.sleep(150)
            val bytes = file.readBytes()
            val range = exchange.requestHeaders.getFirst("Range")?.removePrefix("bytes=")?.split('-')
            val from = range?.first()?.toInt() ?: 0
            val end = range?.getOrNull(1)?.toIntOrNull()?.plus(1) ?: bytes.size
            exchange.responseHeaders.add("Accept-Ranges", "bytes")
            exchange.responseHeaders.add("Content-Type", if (file.extension == "ts") "video/mp2t" else "video/x-matroska")
            if (range != null) exchange.responseHeaders.add("Content-Range", "bytes $from-${end - 1}/${bytes.size}")
            exchange.sendResponseHeaders(if (range != null) 206 else 200, (end - from).toLong())
            exchange.responseBody.use { it.write(bytes, from, end - from) }
        }
        server.start()
        servers += server
        return "http://127.0.0.1:${server.address.port}/$resource"
    }

    /** An HLS playlist of [resource], a transport stream: one segment, or two byte ranges of it. */
    private fun servedHls(resource: String, byteRanges: Boolean): String {
        val segment = served(resource)
        val length = File(javaClass.getResource("/$resource")!!.toURI()).length()
        val half = length / 188 / 2 * 188
        val segments = if (byteRanges) {
            "#EXTINF:10,\n#EXT-X-BYTERANGE:$half@0\n$segment\n#EXTINF:10,\n#EXT-X-BYTERANGE:${length - half}@$half\n$segment"
        } else {
            "#EXTINF:20,\n$segment"
        }
        val playlist = "#EXTM3U\n#EXT-X-VERSION:4\n#EXT-X-TARGETDURATION:20\n#EXT-X-PLAYLIST-TYPE:VOD\n$segments\n#EXT-X-ENDLIST\n"
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            exchange.responseHeaders.add("Content-Type", "application/vnd.apple.mpegurl")
            exchange.sendResponseHeaders(200, playlist.length.toLong())
            exchange.responseBody.use { it.write(playlist.toByteArray()) }
        }
        server.start()
        servers += server
        return "http://127.0.0.1:${server.address.port}/index.m3u8"
    }

    // What the server sends whatever it has to transcode.
    @Test
    fun `plays an HLS playlist`() = listOf(false, true).forEach { byteRanges ->
        withPlayer { player ->
            player.load(MediaSource.Url(servedHls("noise_176x100_20s.ts", byteRanges)))
            player.currentMs.await("under way, byte ranges $byteRanges") { it > 1_000 }
            assertEquals(PlayerState.PLAYING, player.state.value)
        }
    }

    @Test
    fun `a network title is read in bursts with the source left idle in between`() =
        withPlayer(PlayerConfig(hardwareAcceleration = false, readAhead = ReadAhead(bufferKb = 32))) { player ->
            player.load(MediaSource.Url(served("noise_176x100_20s.mkv")))
            player.currentMs.await("under way") { it > 1_000 }
            val bytesRead = List(120) {
                player.vlcPlayer.inputBytesRead().also { delay(50) }
            }
            val reading = bytesRead.zipWithNext { a, b -> b > a }
            val bursts = reading.zipWithNext { was, now -> !was && now }.count { it }
            val longestIdleMs = reading.fold(0 to 0) { (run, best), read ->
                if (read) 0 to best else (run + 1).let { it to maxOf(best, it) }
            }.second * 50
            assertTrue(bursts >= 2 && longestIdleMs >= 1_000, "$bursts bursts, longest idle ${longestIdleMs}ms: $bytesRead")
        }

    @Test
    fun `a pause while the title opens holds it rather than stopping it`() = withPlayer { player ->
        player.load(MediaSource.Url(served("red_176x100_subtitled.mkv")))
        player.pause()
        val held = player.awaitHeld()
        player.play()
        player.currentMs.await("position advancing after play") { it > held + 500 }
        assertEquals(PlayerState.PLAYING, player.state.value)
    }

    /**
     * A title held as it opens reads as paused before the hold reaches the input. A play
     * straight away cancelled the hold, found nothing paused to resume, and left the title
     * playing under a paused state for good.
     */
    @Test
    fun `a play the moment a held title reads as paused plays it`() = listOf(
        { resourceUrl("red_176x100_subtitled.mkv") },
        { served("red_176x100_subtitled.mkv") },
    ).forEach { url -> listOf(false, true).forEach { preloaded ->
        withPlayer { player ->
            if (preloaded) player.setPreloading(true)
            player.load(MediaSource.Url(url()))
            if (!preloaded) player.pause()
            player.state.await("paused") { it == PlayerState.PAUSED }
            if (preloaded) player.setPreloading(false)
            player.play()
            player.state.await("playing, preloaded $preloaded") { it == PlayerState.PLAYING }
            val from = player.currentMs.value
            player.currentMs.await("position advancing, preloaded $preloaded") { it > from + 500 }
            delay(500)
            assertEquals(PlayerState.PLAYING, player.state.value, "preloaded $preloaded")
        }
    } }

    /** Hands out the first [fraction] of the file and then goes away, as a server restarting does. */
    private fun dying(resource: String, fraction: Double): String {
        val bytes = File(javaClass.getResource("/$resource")!!.toURI()).readBytes()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            exchange.responseHeaders.add("Content-Type", "video/x-matroska")
            // Chunked, so the cut reads as a clean end of stream rather than a short body.
            exchange.sendResponseHeaders(200, 0)
            runCatching { exchange.responseBody.write(bytes, 0, (bytes.size * fraction).toInt()) }
            exchange.close()
            Thread { server.stop(0) }.start()
        }
        server.start()
        servers += server
        return "http://127.0.0.1:${server.address.port}/$resource"
    }

    /**
     * libVLC 4 reports a stream that dropped out the same way as a title that ran out. Short
     * of the end it is the former, and an error is what lets the app reconnect instead of
     * moving on to the next episode.
     */
    @Test
    fun `a stream that dies short of the end is an error, not the end`() = withPlayer { player ->
        player.load(MediaSource.Url(dying("red_176x100_subtitled.mkv", fraction = 0.4)))
        val settled = player.state.await("playback to stop") { it == PlayerState.ERROR || it == PlayerState.FINISHED }
        assertEquals(PlayerState.ERROR, settled, "stopped at ${player.currentMs.value} of ${player.durationMs.value}")
        assertTrue(player.error.value != null)
    }

    /** A channel has no end: a live stream that stops has dropped out, however far it got. */
    @Test
    fun `a live stream that stops is an error even at the end of its bytes`() = withPlayer { player ->
        player.load(MediaSource.Url(dying("red_176x100_sar4-3.mkv", fraction = 1.0), live = true))
        val settled = player.state.await("playback to stop") { it == PlayerState.ERROR || it == PlayerState.FINISHED }
        assertEquals(PlayerState.ERROR, settled, "stopped at ${player.currentMs.value} of ${player.durationMs.value}")
    }

    private val quiet = CountDownLatch(1)

    /**
     * Hands out the first [fraction] of the file and then goes quiet with the connection held
     * open, as a link that died without a word does. Only the read that plays the title
     * stalls: the opening read and the jump to the cues at the end are answered in full, as a
     * transfer that is never left idle stays alive.
     */
    private fun stalling(resource: String, fraction: Double): String {
        val bytes = File(javaClass.getResource("/$resource")!!.toURI()).readBytes()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.executor = Executors.newCachedThreadPool()
        server.createContext("/") { exchange ->
            val from = exchange.requestHeaders.getFirst("Range")?.removePrefix("bytes=")?.substringBefore('-')?.toIntOrNull() ?: 0
            exchange.responseHeaders.add("Accept-Ranges", "bytes")
            exchange.responseHeaders.add("Content-Type", "video/x-matroska")
            exchange.responseHeaders.add("Content-Range", "bytes $from-${bytes.size - 1}/${bytes.size}")
            exchange.sendResponseHeaders(206, (bytes.size - from).toLong())
            runCatching {
                exchange.responseBody.use { body ->
                    val stallAt = (bytes.size * fraction).toInt()
                    if (from in 1 until bytes.size / 2) {
                        if (from < stallAt) body.write(bytes, from, stallAt - from)
                        body.flush()
                        quiet.await()
                    } else {
                        // At a network's pace: read to its end at once, the opening read
                        // hands the demuxer the cues before it asks for them.
                        for (at in from until bytes.size step 8_192) {
                            body.write(bytes, at, minOf(8_192, bytes.size - at))
                            body.flush()
                            Thread.sleep(20)
                        }
                    }
                }
            }
        }
        server.start()
        servers += server
        return "http://127.0.0.1:${server.address.port}/$resource"
    }

    private suspend fun DesktopPlayer.frozen() {
        var last = currentMs.value
        var still = 0
        while (still < 15) {
            delay(100)
            if (currentMs.value == last) still++ else still = 0
            last = currentMs.value
        }
    }

    /**
     * A transfer that goes quiet freezes the picture, and the input reading it must still
     * stop when asked: one that cannot is a player nothing else will ever play on.
     */
    @Test
    fun `a title whose transfer went quiet still stops, and the next one plays`() = withPlayer { player ->
        player.load(MediaSource.Url(stalling("noise_176x100_20s.mkv", fraction = 0.4)))
        player.currentMs.await("under way") { it > 300 }
        player.frozen()
        player.isBuffering.await("the spinner up over the frozen picture") { it }
        player.stop()
        val stopped = runCatching {
            withTimeout(5_000) { while (player.vlcPlayer.inputState() !in setOf(VlcInputState.Stopped, VlcInputState.Idle, VlcInputState.Error)) delay(50) }
        }
        assertTrue(stopped.isSuccess, "the input is still ${player.vlcPlayer.inputState()} 5s after stop")
        player.load(MediaSource.Url(resourceUrl("red_176x100_sar4-3.mkv")))
        player.currentMs.await("the next title under way") { it > 300 }
    }

    private val servers = mutableListOf<HttpServer>()

    @kotlin.test.AfterTest
    fun stopServers() {
        quiet.countDown()
        servers.forEach { it.stop(0) }
    }

    // libVLC reports a held title's clock once if its first picture took over 250 ms, and on the
    // subtitled clip, whose pictures are far out of order, that clock starts about a second ahead.
    private suspend fun DesktopPlayer.awaitHeld(): Long {
        state.await("held") { it == PlayerState.PAUSED }
        delay(1_000)
        val held = currentMs.value
        delay(500)
        assertEquals(PlayerState.PAUSED to held, state.value to currentMs.value)
        return held
    }

    private fun preloads(url: String) = withPlayer { player ->
        player.setPreloading(true)
        player.load(MediaSource.Url(url))
        val held = player.awaitHeld()
        player.setPreloading(false)
        player.play()
        player.currentMs.await("position advancing after play") { it > held + 500 }
        assertEquals(PlayerState.PLAYING, player.state.value)
    }
}
