package dev.kobbler.kobplayer

import kotlinx.coroutines.delay
import org.jetbrains.skia.Bitmap
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DesktopVideoTest {

    @Test
    fun vlcRendersIntoTexturesTheUiDrawsWithoutACopy() {
        listOf(
            "red_176x100_sar4-3.mkv" to (234 to 100),
            "red_160x90_hevc10.mkv" to (160 to 90),
        ).forEach { (clip, displaySize) ->
            withPlayer { player ->
                player.load(MediaSource.Url(resourceUrl(clip)))
                player.videoSize.await("$clip's display size") { it == displaySize }
                assertPaintsRed(assertNotNull(awaitFrame(player.video!!), "$clip never produced a frame"), clip)
            }
        }
    }

    @Test
    fun rendersAtTheSizeTheUiShowsThePictureAt() = withPlayer { player ->
        player.video!!.reportSize(300, 200)
        player.load(MediaSource.Url(resourceUrl("red_176x100_sar4-3.mkv")))
        val frame = assertNotNull(awaitFrame(player.video!!) { it.width == 300 && it.height == 200 }, "no 300×200 frame")
        assertPaintsRed(frame, "stretched to the reported size")
    }

    // Nucleus replaces the window's GL context and its Skia context with it, on a resize or a
    // fullscreen switch: frames go on drawing, through textures of the new context's own.
    @Test
    fun drawsThroughANewUiContextAfterTheOldOneIsReplaced() = withPlayer { player ->
        player.load(MediaSource.Url(resourceUrl("red_176x100_sar4-3.mkv")))
        assertPaintsRed(assertNotNull(awaitFrame(player.video!!)), "first UI context")
        val replacement = TestGlHost(TestGl.display)
        assertPaintsRed(assertNotNull(awaitFrame(player.video!!, replacement)), "replacement UI context")
    }

    @Test
    fun keepsThePictureUpright() = withPlayer { player ->
        player.load(MediaSource.Url(resourceUrl("red_over_blue_176x100.mkv")))
        val frame = assertNotNull(awaitFrame(player.video!!))
        assertTrue(frame.isRed(frame.width / 2, frame.height / 4), "top is #%08x".format(frame.getColor(frame.width / 2, frame.height / 4)))
        assertTrue(frame.isBlue(frame.width / 2, frame.height * 3 / 4), "bottom is #%08x".format(frame.getColor(frame.width / 2, frame.height * 3 / 4)))
    }

    @Test
    fun gpuDecodedPicturesGoStraightToTheRendererOnTheGpu() {
        val node = vaapiRenderNode() ?: return
        val log = File.createTempFile("vlc", ".log")
        try {
            withPlayer(PlayerConfig(), vlcLog = log) { player ->
                player.setVideoDecoding(VideoDecoding.Gpu(node))
                player.load(MediaSource.Url(resourceUrl("red_176x100_sar4-3.mkv")))
                assertPaintsRed(assertNotNull(awaitFrame(player.video!!)), "VA-API on $node")
            }
            val text = log.readText()
            assertTrue(VaapiInterop in text, "VLC never imported VA-API surfaces as GL textures:\n" + text.lines().filter { "glinterop" in it || "vaapi" in it }.joinToString("\n"))
        } finally {
            log.delete()
        }
    }

    // NVDEC deinterlaces inside the decoder, so VLC's own double-rate deinterlacers never see
    // the fields: unless NVDEC hands each one over as a picture, 50i plays at 25 pictures a second.
    @Test
    fun nvdecShowsEachFieldOfInterlacedVideoAsAPicture() {
        val node = nvidiaRenderNode() ?: return
        val log = File.createTempFile("vlc", ".log")
        try {
            withPlayer(PlayerConfig(), vlcLog = log) { player ->
                player.setVideoDecoding(VideoDecoding.Gpu(node))
                player.load(MediaSource.Url(resourceUrl("red_320x192_25i.mkv")))
                assertPaintsRed(assertNotNull(awaitFrame(player.video!!)), "NVDEC on $node")
                val sink = player.video!!
                val before = sink.framesRendered.get()
                delay(1_000)
                val perSecond = sink.framesRendered.get() - before
                assertTrue(perSecond in 45..55, "$perSecond pictures in a second of 25i")
            }
            assertTrue(NvdecDecoder in log.readText(), "NVDEC did not decode the clip")
        } finally {
            log.delete()
        }
    }

    @Test
    fun subtitlesDrawOverGpuDecodedPictures() = withPlayer(PlayerConfig()) { player ->
        player.video!!.reportSize(352, 200)
        player.load(MediaSource.Url(resourceUrl("red_176x100_subtitled.mkv"), subtitleOrdinal = 0))
        assertNotNull(awaitFrame(player.video!!) { it.hasBrightPixel() }, "no subtitle drawn over the picture")
        assertTrue(player.gpuDecodeRequested)
    }

    @Test
    fun turningSubtitlesOnKeepsDecodingOnTheGpu() = withPlayer(PlayerConfig()) { player ->
        player.load(MediaSource.Url(resourceUrl("red_176x100_subtitled.mkv"), subtitlesOff = true))
        assertNotNull(awaitFrame(player.video!!))
        assertTrue(player.gpuDecodeRequested)
        val track = awaitSubtitleTrack(player)

        player.selectSubtitleTrack(track)

        assertTrue(player.gpuDecodeRequested, "selecting subtitles reopened the title on the CPU")
        player.selectedSubtitleTrack.await("the subtitle track selected") { it == track }
    }

    private fun Bitmap.hasBrightPixel() = (0 until width step 2).any { x -> (0 until height step 2).any { y -> isBright(x, y) } }

    private suspend fun awaitSubtitleTrack(player: DesktopPlayer): TrackInfo {
        repeat(500) {
            player.subtitleTracks.value.firstOrNull()?.let { return it }
            delay(20)
        }
        error("no subtitle track")
    }

    @Test
    fun playsFileUrlsInEveryFormJavaWritesThem() {
        val file = File(javaClass.getResource("/red_176x100_sar4-3.mkv")!!.toURI())
        listOf(file.toURI().toString(), file.toPath().toUri().toString()).forEach { url ->
            withPlayer(PlayerConfig()) { player ->
                player.load(MediaSource.Url(url))
                assertNotNull(awaitFrame(player.video!!), url)
            }
        }
    }

    @Test
    fun seeksMatroskaOverTheNetworkToItsCues() {
        assertTrue("demux=mkv_trusted,any" in vlcMediaOptions(MediaSource.Url("https://x/y.mkv"), PlayerConfig()))
    }

    @Test
    fun seeksMpegAudioBySample() {
        val options = vlcMediaOptions(MediaSource.Url("https://x/a", mpegAudio = true), PlayerConfig(audioOnly = true))
        assertTrue("demux=avformat,any" in options, "$options")
        assertTrue(options.none { it.startsWith("demux=mkv") }, "$options")
    }

    // An m4b or mp3 can carry its cover as a video track; an audio player with no video sink
    // would decode it, and on desktop let VLC open a window of its own to show it.
    @Test
    fun audioOnlyPlayersNeverOpenVideo() {
        val src = MediaSource.Url("https://x/y.m4b")
        assertTrue("no-video" in vlcMediaOptions(src, PlayerConfig(audioOnly = true)))
        assertTrue("no-video" !in vlcMediaOptions(src, PlayerConfig()))
    }

    // VLC shows a GPU-decoded picture only by importing it into the UI's GL context. A VA-API
    // picture from another GPU fails that, and libavcodec's fall back to the CPU then aborts
    // the process: VA-API decodes on the UI's GPU or not at all.
    @Test
    fun decodesOnTheGpuTheUiRendersWith() {
        val intel = "/dev/dri/renderD128"
        val nvidia = "/dev/dri/renderD129"
        val amd = "/dev/dri/renderD130"
        val vendors = mapOf(intel to "0x8086", nvidia to "0x10de", amd to "0x1002")
        val vaapi = { node: String -> DecoderDevice("vaapi_drm", node) }
        val nvdec = DecoderDevice("nvdec", null)
        val cpu = DecoderDevice("none", null)
        listOf(
            Triple(VideoDecoding.Software, intel, cpu),
            Triple(VideoDecoding.Auto, intel, vaapi(intel)),
            Triple(VideoDecoding.Auto, amd, vaapi(amd)),
            Triple(VideoDecoding.Auto, nvidia, nvdec),
            Triple(VideoDecoding.Auto, null, cpu),
            Triple(VideoDecoding.Gpu(intel), intel, vaapi(intel)),
            Triple(VideoDecoding.Gpu(intel), nvidia, cpu),
            Triple(VideoDecoding.Gpu(intel), null, cpu),
            Triple(VideoDecoding.Gpu(nvidia), intel, nvdec),
            Triple(VideoDecoding.Gpu(nvidia), nvidia, nvdec),
        ).forEach { (decoding, ui, expected) ->
            assertEquals(expected, decoderDevice(decoding, ui, vendors::get), "$decoding with the UI on $ui")
        }
    }

    // ffmpeg's VDPAU hwaccel aborts the whole process under frame threading, and VLC tries it
    // whenever VA-API pictures cannot be shown: VA-API or the CPU, nothing else.
    @Test
    fun libavcodecNeverTriesVdpau() {
        listOf(
            DecoderDevice("vaapi_drm", "/dev/dri/renderD128") to "vaapi",
            DecoderDevice("nvdec", null) to "vaapi",
            DecoderDevice("any", null) to "vaapi",
            DecoderDevice("none", null) to "none",
        ).forEach { (device, hw) -> assertEquals(listOf("avcodec-hw=$hw"), device.vlcOptions, device.name) }
    }

    private companion object {
        const val VaapiInterop = "using glinterop module \"glinterop_vaapi\""
        const val NvdecDecoder = "using video decoder module \"nvdec\""
    }
}
