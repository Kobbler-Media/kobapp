package dev.kobbler.kobplayer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.rememberWindowState
import dev.nucleusframework.application.Window
import dev.nucleusframework.application.nucleusApplication
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import kotlin.system.exitProcess

/**
 * Plays each case in a real Nucleus window, through VideoSurface as the app does, muted, and
 * reports what playback cost. Run it through playback-probe.sh, which gives it a headless KWin.
 */
fun main(args: Array<String>) {
    val options = ProbeOptions.parse(args)
    options.out.mkdirs()
    nucleusApplication(emptyArray()) {
        Window(
            onCloseRequest = ::exitApplication,
            title = "kobplayer probe",
            state = rememberWindowState(size = DpSize(options.width.dp, options.height.dp)),
        ) {
            ProbeWindow(options) { exitCode ->
                exitApplication()
                exitProcess(exitCode)
            }
        }
    }
}

internal class ProbeOptions(
    val cases: List<Pair<String, String>>,
    val seconds: Long,
    val warmupSeconds: Long,
    val burn: Int,
    val out: File,
    val width: Int,
    val height: Int,
) {
    companion object {
        const val Usage = "playback-probe.sh [--seconds N] [--warmup N] [--burn N] [--out DIR] [--size WxH] media[@auto|@cpu|@/dev/dri/renderDN] ..."

        fun parse(args: Array<String>): ProbeOptions {
            val flags = HashMap<String, String>()
            val cases = ArrayList<Pair<String, String>>()
            var i = 0
            while (i < args.size) {
                val arg = args[i++]
                if (arg.startsWith("--")) flags[arg.removePrefix("--")] = args.getOrNull(i++) ?: error(Usage) else cases += case(arg)
            }
            require(cases.isNotEmpty()) { Usage }
            val (w, h) = (flags["size"] ?: "1920x1080").split('x').map(String::toInt)
            return ProbeOptions(
                cases = cases,
                seconds = flags["seconds"]?.toLong() ?: 20,
                warmupSeconds = flags["warmup"]?.toLong() ?: 3,
                burn = flags["burn"]?.toInt() ?: 0,
                out = File(flags["out"] ?: "build/probe").absoluteFile,
                width = w,
                height = h,
            )
        }

        // A decoding choice follows the last @, so URLs with credentials still parse.
        private fun case(arg: String): Pair<String, String> {
            val at = arg.lastIndexOf('@')
            val choice = arg.substring(at + 1)
            val (media, decoding) = if (at > 0 && (choice in setOf("auto", "cpu") || choice.startsWith("/dev/"))) arg.substring(0, at) to choice else arg to "auto"
            val url = if ("://" in media) media else File(media).absoluteFile.toPath().toUri().toString()
            return url to decoding
        }
    }
}

@Composable
private fun ProbeWindow(options: ProbeOptions, onDone: (Int) -> Unit) {
    var player by remember { mutableStateOf<DesktopPlayer?>(null) }
    val newFrames = remember { ArrayList<Long>() }
    val uiFrames = remember { ArrayList<Long>() }
    val host by rememberUpdatedState(rememberNucleusGlHost())
    var capture by remember { mutableStateOf<Capture?>(null) }
    val drawnSeen = remember { AtomicLong() }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        player?.let { VideoSurface(it, Modifier.fillMaxSize()) }
        // Timed in a draw that, like VideoSurface's, runs only when a new picture arrives: a
        // frame loop of the probe's own would keep the UI drawing at the display's rate.
        Canvas(Modifier.fillMaxSize()) {
            val now = System.nanoTime()
            player?.video?.let { video ->
                video.frameVersion.intValue
                val drawn = video.framesDrawn.get()
                if (drawnSeen.getAndSet(drawn) != drawn) newFrames += now
            }
            uiFrames += now
            val request = capture ?: return@Canvas
            capture = null
            request.complete(host?.let { readBack(it, request.sink, request.file) } ?: "no OpenGL render context")
        }
    }

    LaunchedEffect(Unit) {
        val report = StringBuilder()
        var failed = false
        if (host == null) report.appendLine("no OpenGL render context from Nucleus: VideoSurface draws nothing here")
        options.cases.forEachIndexed { index, (url, decoding) ->
            val result = runCatching { probe(index, url, decoding, options, { sink, file -> Capture(sink, file).also { capture = it }.await() }, { player = it }, newFrames, uiFrames) }
                .getOrElse { failed = true; "case ${index + 1}: $url @$decoding FAILED: ${it.stackTraceToString().lines().take(12).joinToString("\n")}\n" }
            report.appendLine(result)
            println(result)
        }
        File(options.out, "report.txt").writeText(report.toString())
        println("report: ${File(options.out, "report.txt")}")
        onDone(if (failed) 1 else 0)
    }
}

private suspend fun probe(
    index: Int,
    url: String,
    decoding: String,
    options: ProbeOptions,
    readBack: suspend (VlcVideoSink, File) -> String,
    show: (DesktopPlayer?) -> Unit,
    newFrames: MutableList<Long>,
    uiFrames: MutableList<Long>,
): String {
    val name = "case${index + 1}"
    val log = File(options.out, "$name.vlc.log").apply { delete() }
    val player = DesktopPlayer(Dispatchers.Default + SupervisorJob(), PlayerConfig(hardwareAcceleration = decoding != "cpu"), log.path)
    try {
        player.setMuted(true)
        player.setVideoDecoding(
            when {
                decoding == "cpu" -> VideoDecoding.Software
                decoding.startsWith("/dev/") -> VideoDecoding.Gpu(decoding)
                else -> VideoDecoding.Auto
            },
        )
        show(player)
        player.load(MediaSource.Url(url))
        withTimeout(60_000) { player.state.first { it == PlayerState.PLAYING } }
        delay(options.warmupSeconds * 1000)

        val sink = player.video!!
        val burners = List(options.burn) { ProcessBuilder("sh", "-c", "while :; do :; done").start() }
        try {
            newFrames.clear()
            uiFrames.clear()
            val rendered = sink.framesRendered.get()
            val drawn = sink.framesDrawn.get()
            val importsFailed = sink.importsFailed.get()
            val before = ProcessSample.now()
            delay(options.seconds * 1000)
            val after = ProcessSample.now()
            val seconds = (after.wallNs - before.wallNs) / 1e9
            val renderedFps = (sink.framesRendered.get() - rendered) / seconds
            val drawnFps = (sink.framesDrawn.get() - drawn) / seconds
            val gaps = newFrames.toList().gapsMs()
            val uiGaps = uiFrames.toList().gapsMs()
            val path = VlcPath(log)
            val frame = withTimeout(5_000) { readBack(sink, File(options.out, "$name.png")) }
            return buildString {
                appendLine("case ${index + 1}: $url @$decoding, ${options.seconds}s, ${options.burn} busy-loop process(es)")
                appendLine("  ui renders on: ${VideoGl.renderNode()?.let { "$it (${pciVendor(it)})" } ?: "no GPU (software)"} · decoder chosen: ${player.gpuDecodeRequested.let { if (it) "GPU" else "CPU" }}")
                appendLine("  vlc path: decoder device ${path.decoderDevice} · video decoder ${path.videoDecoder} · hwaccel tried ${path.hwaccel} · glinterop ${path.interop} · deinterlace ${path.deinterlace}")
                appendLine("  cpu: %.0f%% of one core (%d cores)".format(cpuPercent(before, after), Runtime.getRuntime().availableProcessors()))
                appendLine("  gpu busy: " + busyPercent(before, after).filterValues { it >= 0.05 }.entries.sortedBy { it.key }.joinToString(" · ") { "%s %.1f%%".format(it.key, it.value) }.ifEmpty { "none reported" })
                appendLine("  video: VLC rendered %.1f fps, UI drew %.1f fps (%d overtaken), output ${sink.renderSize?.let { "${it.first}×${it.second}" }}".format(renderedFps, drawnFps, ((renderedFps - drawnFps) * seconds).toLong()))
                appendLine("  gaps between new frames on screen: p50 %.1f · p95 %.1f · max %.1f ms (%d frames)".format(gaps.percentile(0.5), gaps.percentile(0.95), gaps.maxOrNull() ?: Double.NaN, gaps.size + 1))
                appendLine("  ui: %.1f fps, p95 %.1f · max %.1f ms between frames".format(uiGaps.size / seconds, uiGaps.percentile(0.95), uiGaps.maxOrNull() ?: Double.NaN))
                appendLine("  vlc dropped ${path.tooLate} late picture(s) over the whole run · ${sink.importsFailed.get() - importsFailed} frame(s) the UI context could not take in")
                appendLine("  frame: $frame")
            }
        } finally {
            burners.forEach(Process::destroy)
        }
    } finally {
        show(null)
        player.release()
    }
}

private class Capture(val sink: VlcVideoSink, val file: File) : CompletableDeferred<String> by CompletableDeferred()

// The frame as the UI's own GL context sees it, drawn into an offscreen surface during a UI
// draw, where Nucleus has its context current, and read back: skiko encodes only raster images.
private fun readBack(host: GlHost, sink: VlcVideoSink, file: File): String {
    val (w, h) = sink.renderSize ?: return "no frames"
    val bitmap = host.current {
        Surface.makeRenderTarget(host.skia, false, ImageInfo.makeN32Premul(w, h)).use { surface ->
            if (!sink.draw(surface.canvas, Rect.makeWH(w.toFloat(), h.toFloat()), host)) return@current "the sink had no picture"
            Bitmap().takeIf { it.allocN32Pixels(w, h) && surface.readPixels(it, 0, 0) } ?: "reading pixels back failed"
        }
    } ?: return "the UI's GL context was not current"
    if (bitmap is String) return "nothing to draw: $bitmap"
    file.writeBytes(Image.makeFromBitmap(bitmap as Bitmap).use { it.encodeToData(EncodedImageFormat.PNG)!!.bytes })
    return "$file ($w×$h)"
}
