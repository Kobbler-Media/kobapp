package dev.kobbler.app

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.nucleusframework.application.Window
import dev.nucleusframework.application.nucleusApplication
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import dev.kobbler.app.ui.player.PlaybackExit
import dev.kobbler.kobplayer.OfferVideoDisplay
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.skia.Image

fun main(args: Array<String>) {
    // Nucleus turns touchpad swipes into pan gestures, which lists ignore; as wheel scrolls they move them.
    System.setProperty("nucleus.tao.trackpadPanEvents", "false")
    app(args)
}

private fun app(args: Array<String>) = nucleusApplication(args) {
    val icon = remember {
        val bytes = Thread.currentThread().contextClassLoader
            .getResourceAsStream("icon.png")?.readBytes()
        bytes?.let { BitmapPainter(Image.makeFromEncoded(it).toComposeImageBitmap()) }
    }

    val windowState = rememberPersistedWindowState()
    var isFullscreen by remember { mutableStateOf(false) }
    PersistWindowState(windowState, isFullscreen)

    // Save pre-fullscreen state so we can restore it exactly
    var savedPlacement by remember { mutableStateOf(WindowPlacement.Maximized) }
    var savedSize by remember { mutableStateOf(DpSize(1280.dp, 800.dp)) }
    var savedPosition: WindowPosition by remember { mutableStateOf(WindowPosition.PlatformDefault) }

    fun toggleFullscreen() {
        if (!isFullscreen) {
            savedPlacement = windowState.placement
            savedSize = windowState.size
            savedPosition = windowState.position
        }
        isFullscreen = !isFullscreen
    }

    // First composition is not a fullscreen exit: restoring then would throw away the
    // window's remembered size and position.
    var wasFullscreen by remember { mutableStateOf(false) }
    LaunchedEffect(isFullscreen) {
        if (isFullscreen) {
            wasFullscreen = true
            windowState.placement = WindowPlacement.Fullscreen
        } else if (wasFullscreen) {
            // Fullscreen → Maximized is broken on Linux (JB issue #4006).
            // Go to Floating first with the saved size/position pre-applied
            // so the brief intermediate state is the right size, then maximize
            // if that was the previous placement.
            windowState.size = savedSize
            windowState.position = savedPosition
            windowState.placement = WindowPlacement.Floating
            if (savedPlacement == WindowPlacement.Maximized) {
                delay(50)
                windowState.placement = WindowPlacement.Maximized
            }
        }
    }

    val closeScope = rememberCoroutineScope()
    Window(
        onCloseRequest = {
            closeScope.launch {
                PlaybackExit.flush()
                exitApplication()
            }
        },
        title = "Kobbler",
        state = windowState,
        icon = icon,
        onPreviewKeyEvent = { event ->
            if (event.type == KeyEventType.KeyDown && event.key == Key.F11) {
                toggleFullscreen()
                true
            } else if (event.type == KeyEventType.KeyDown && event.key == Key.Escape && isFullscreen) {
                toggleFullscreen()
                true
            } else false
        },
    ) {
        OfferVideoDisplay()
        Box(Modifier.dropScrollEchoes()) {
            App(
                onToggleFullscreen = ::toggleFullscreen,
                isFullscreen = isFullscreen,
            )
        }
    }
}
