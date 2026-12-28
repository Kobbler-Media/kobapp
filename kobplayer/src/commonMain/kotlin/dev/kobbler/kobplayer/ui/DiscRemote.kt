package dev.kobbler.kobplayer.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.kobbler.kobplayer.DiscKey
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

private const val FadesAfterMs = 4_000L
private const val FadedAlpha = 0.5f
private val KeySize = 56.dp

/** A disc remote for a finger, in a corner of the picture until it is dragged off what it covers, by [offset]. */
@Composable
internal fun DiscRemote(disc: DiscControls, colors: PlayerColors, offset: MutableState<Offset>, onHide: () -> Unit, modifier: Modifier = Modifier) {
    var moved by offset
    var size by remember { mutableStateOf(IntSize.Zero) }
    var touches by remember { mutableIntStateOf(0) }
    var faded by remember { mutableStateOf(false) }
    LaunchedEffect(touches) {
        faded = false
        delay(FadesAfterMs)
        faded = true
    }
    val alpha by animateFloatAsState(if (faded) FadedAlpha else 1f, tween(300))
    val press = { key: DiscKey -> touches++; disc.onKey(key) }

    BoxWithConstraints(modifier.fillMaxSize().windowInsetsPadding(playerChromeInsets).padding(12.dp)) {
        val upright = maxHeight > maxWidth
        val home = Offset((constraints.maxWidth - size.width) / if (upright) 2f else 1f, (constraints.maxHeight - size.height).toFloat())
        fun onScreen(at: Offset) = Offset(
            at.x.coerceIn(0f, (constraints.maxWidth - size.width).coerceAtLeast(0).toFloat()),
            at.y.coerceIn(0f, (constraints.maxHeight - size.height).coerceAtLeast(0).toFloat()),
        )
        Column(
            Modifier
                .offset { onScreen(home + moved).let { IntOffset(it.x.roundToInt(), it.y.roundToInt()) } }
                .onSizeChanged { size = it }
                .graphicsLayer { this.alpha = alpha }
                .pointerInput(constraints) {
                    detectDragGestures(onDragStart = { touches++ }) { change, by ->
                        change.consume()
                        moved = onScreen(home + moved + by) - home
                    }
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val fill = colors.scrim.copy(alpha = 0.72f)
            Box(
                Modifier.size(KeySize * 3).clip(CircleShape).background(fill)
                    .pointerInput(disc) { detectTapGestures { press(keyNearest(it - Offset(this.size.width / 2f, this.size.height / 2f))) } },
            ) {
                RemoteKey("Up", Icons.Rounded.KeyboardArrowUp, colors, Modifier.align(Alignment.TopCenter)) { press(DiscKey.Up) }
                RemoteKey("Left", Icons.Rounded.KeyboardArrowLeft, colors, Modifier.align(Alignment.CenterStart)) { press(DiscKey.Left) }
                RemoteKey("OK", null, colors, Modifier.align(Alignment.Center).background(colors.soft, CircleShape)) { press(DiscKey.Select) }
                RemoteKey("Right", Icons.Rounded.KeyboardArrowRight, colors, Modifier.align(Alignment.CenterEnd)) { press(DiscKey.Right) }
                RemoteKey("Down", Icons.Rounded.KeyboardArrowDown, colors, Modifier.align(Alignment.BottomCenter)) { press(DiscKey.Down) }
            }
            Row(Modifier.pointerInput(Unit) { detectTapGestures() }.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PillButton("Pop-up menu", { touches++; disc.onPopup() }, colors, rowSize(PlayerChrome.Touch), icon = Icons.Outlined.Album, word = "Pop-up", fill = fill)
                RoundButton("Hide remote", Icons.Outlined.Close, onHide, colors, 48.dp, 20.dp, fill = fill)
            }
        }
    }
}

/** The arrow a press between the keys is meant for, [from] the middle of the dial. */
private fun keyNearest(from: Offset): DiscKey = when {
    abs(from.x) > abs(from.y) -> if (from.x < 0) DiscKey.Left else DiscKey.Right
    else -> if (from.y < 0) DiscKey.Up else DiscKey.Down
}

@Composable
private fun RemoteKey(label: String, icon: ImageVector?, colors: PlayerColors, modifier: Modifier, onPress: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val tint = if (pressed) colors.onPrimary else colors.primary
    Box(
        Modifier.size(KeySize).then(modifier).clip(CircleShape)
            .then(if (pressed) Modifier.background(colors.primary) else Modifier)
            .clickable(source, indication = null, role = Role.Button, onClick = onPress)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) Icon(icon, null, tint = tint, modifier = Modifier.size(34.dp))
        else Text(label, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = tint, modifier = Modifier.clearAndSetSemantics {})
    }
}
