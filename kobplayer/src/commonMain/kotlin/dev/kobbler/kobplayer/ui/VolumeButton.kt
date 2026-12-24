package dev.kobbler.kobplayer.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay

/** Mute on a click; the slider opens upwards while pointed at, so nothing in the row moves. */
@Composable
internal fun VolumeButton(control: VolumeControl, colors: PlayerColors, size: RowSize, modifier: Modifier) {
    val source = remember { MutableInteractionSource() }
    val sliderSource = remember { MutableInteractionSource() }
    val pointed by source.collectIsHoveredAsState()
    val onSlider by sliderSource.collectIsHoveredAsState()
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(pointed, onSlider) {
        // Long enough to cross the gap between the button and the slider.
        if (!pointed && !onSlider) delay(250)
        open = pointed || onSlider
    }
    val silent = control.muted || control.volume <= 0.001f
    Box(Modifier.hoverable(source)) {
        RoundButton(
            if (silent) "Unmute" else "Mute",
            if (silent) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
            control.onMute, colors, size.height, size.icon, modifier,
        )
        if (open) {
            val density = LocalDensity.current
            Popup(remember(density) { StraightAbove(with(density) { 4.dp.roundToPx() }) }, properties = PopupProperties(focusable = false)) {
                VolumeSlider(control, colors, Modifier.hoverable(sliderSource))
            }
        }
    }
}

@Composable
private fun VolumeSlider(control: VolumeControl, colors: PlayerColors, modifier: Modifier) {
    val current by rememberUpdatedState(control)
    Box(
        modifier
            .size(44.dp, 140.dp)
            .background(colors.menuBackground, RoundedCornerShape(22.dp))
            .semantics { contentDescription = "Volume" }
            .pointerInput(Unit) { detectTapGestures { current.onVolume((1f - it.y / size.height).coerceIn(0f, 1f)) } }
            .pointerInput(Unit) { detectVerticalDragGestures { change, _ -> current.onVolume((1f - change.position.y / size.height).coerceIn(0f, 1f)) } }
            .padding(vertical = 16.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(Modifier.width(6.dp).fillMaxHeight().background(colors.seekBarInactive, RoundedCornerShape(3.dp)))
        Box(Modifier.width(6.dp).fillMaxHeight(if (control.muted) 0f else control.volume.coerceIn(0f, 1f)).background(colors.accent, RoundedCornerShape(3.dp)))
    }
}

private class StraightAbove(private val gap: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) =
        IntOffset(anchorBounds.center.x - popupContentSize.width / 2, anchorBounds.top - gap - popupContentSize.height)
}
