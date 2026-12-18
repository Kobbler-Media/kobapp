package dev.kobbler.kobplayer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.skiaCanvas
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import dev.nucleusframework.window.tao.TaoOpenGlRenderContext
import dev.nucleusframework.window.tao.rememberTaoGpuRenderContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.DirectContext
import org.jetbrains.skia.Rect

@Composable
actual fun rememberPlayer(config: PlayerConfig): Player {
    val scope = rememberCoroutineScope()
    val player = remember { createPlayer(config, scope.coroutineContext) }

    LaunchedEffect(Unit) {
        if (config.engine == PlayerEngine.Vlc) withContext(Dispatchers.IO) { DesktopPlayer.prepareLibraries() }
    }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    return player
}

fun createPlayer(config: PlayerConfig, parentContext: kotlin.coroutines.CoroutineContext = Dispatchers.Main): Player =
    when (config.engine) {
        PlayerEngine.Vlc -> DesktopPlayer(parentContext, config)
        PlayerEngine.Mpv -> DesktopMpvPlayer(parentContext, config)
    }

@Composable
actual fun rememberPlayerFactory(): (PlayerConfig) -> Player {
    val scope = rememberCoroutineScope()
    return remember { { config -> createPlayer(config, scope.coroutineContext) } }
}

@Composable
actual fun VideoSurface(
    player: Player,
    modifier: Modifier,
    overlay: @Composable (Player) -> Unit,
) {
    val desktop = player as DesktopVideoPlayer
    val video = desktop.video
    val ratio by player.aspectRatio.collectAsState()
    val videoSize by player.videoSize.collectAsState()
    val crop by desktop.pictureCrop.collectAsState()
    var container by remember { mutableStateOf(IntSize.Zero) }
    val host = rememberNucleusGlHost()

    val (vw, vh) = videoSize
    val frame = videoFrameRect(ratio, vw, vh, container.width, container.height, crop)
    if (video != null && frame.width > 0 && frame.height > 0) {
        SideEffect { video.reportSize(frame.width, frame.height) }
    }

    Box(modifier.onSizeChanged { container = it }) {
        Canvas(Modifier.matchParentSize()) {
            if (video == null || host == null) return@Canvas
            video.frameVersion.intValue
            clipRect {
                drawIntoCanvas {
                    val rect = Rect.makeXYWH(frame.left.toFloat(), frame.top.toFloat(), frame.width.toFloat(), frame.height.toFloat())
                    video.draw(it.skiaCanvas, rect, host)
                }
            }
        }

        overlay(player)
    }
}

@Composable
actual fun rememberPlayerAsync(config: PlayerConfig): Player? {
    val scope = rememberCoroutineScope()
    var player by remember { mutableStateOf<Player?>(null) }

    LaunchedEffect(config) {
        player = withContext(Dispatchers.IO) {
            if (config.engine == PlayerEngine.Vlc) DesktopPlayer.prepareLibraries()
            createPlayer(config, scope.coroutineContext)
        }
    }

    DisposableEffect(Unit) {
        onDispose { player?.release() }
    }

    return player
}

/**
 * Tells the players which GPU and EGL display the window renders with. Call it at the window's
 * root: a title opened before then decodes on the CPU, since only the UI's own GPU can hand
 * VLC's pictures over without a copy.
 */
@Composable
fun OfferVideoDisplay() {
    rememberNucleusGlHost()
}

@Composable
internal fun rememberNucleusGlHost(): GlHost? {
    val host = (rememberTaoGpuRenderContext() as? TaoOpenGlRenderContext)?.let { remember(it) { NucleusGlHost(it) } }
    // Outside a draw, Nucleus lends its context only while no new one is on the way.
    LaunchedEffect(host) {
        if (host == null) return@LaunchedEffect
        while (true) {
            host.current(Egl::currentDisplay)?.let { return@LaunchedEffect VideoGl.offer(it) }
            withFrameNanos {}
        }
    }
    return host
}

private class NucleusGlHost(private val context: TaoOpenGlRenderContext) : GlHost {
    override val skia: DirectContext get() = context.skiaContext

    override fun <T> current(block: () -> T): T? = context.withContextCurrent(block)
}
