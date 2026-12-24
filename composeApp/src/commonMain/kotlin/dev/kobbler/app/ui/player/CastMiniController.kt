package dev.kobbler.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Cast
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.FadeInImage
import dev.kobbler.app.ui.components.tvAutoGlow
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.focusKeyGroup
import dev.kobbler.kobplayer.ui.MediaSeekBar
import dev.kobbler.kobplayer.ui.PillButton
import dev.kobbler.kobplayer.ui.PlayerChrome
import dev.kobbler.kobplayer.ui.formatTime
import dev.kobbler.kobplayer.ui.rowSize

private val BarFrom = 720.dp
private val WordsFrom = 1100.dp

/** What a viewer can do to a cast from here; both sizes of the controller take the same set. */
class CastControls(
    val onPlayPause: () -> Unit,
    val onSeekTo: (Long) -> Unit,
    val onPlayHere: () -> Unit,
    val onStop: () -> Unit,
    val volume: Float? = null,
    val onVolume: (Float) -> Unit = {},
    val hereLabel: String = "Play here",
)

internal fun playHereLabel(formFactor: FormFactor) = when (formFactor) {
    FormFactor.Phone -> "Play on this phone"
    FormFactor.Desktop -> "Play on this computer"
    else -> "Play here"
}

/** A card on a phone, a bar across the foot of a wide window. */
@Composable
fun CastMiniController(
    session: CastSessionDto,
    art: String?,
    controls: CastControls,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = KobappTheme.colors
    BoxWithConstraints(modifier.focusKeyGroup("cast").fillMaxWidth()) {
        val wide = maxWidth >= BarFrom
        val worded = maxWidth >= WordsFrom
        val shape = if (wide) RectangleShape else RoundedCornerShape(16.dp)
        Column(horizontalAlignment = Alignment.End, modifier = if (wide) Modifier else Modifier.padding(8.dp)) {
            session.skip?.let { CastSkipButton(it, controls.onSeekTo, Modifier.padding(bottom = 8.dp, end = if (wide) 16.dp else 0.dp)) }
            Box(
                Modifier.fillMaxWidth().clip(shape).background(colors.elev2)
                    .pointerInput(onExpand) { detectTapGestures { onExpand() } }
                    .padding(horizontal = if (wide) 20.dp else 8.dp, vertical = 8.dp),
            ) {
                if (wide) WideBar(session, art, controls, worded, onExpand) else Card(session, art, controls)
            }
        }
    }
}

@Composable
private fun Card(session: CastSessionDto, art: String?, controls: CastControls) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Thumbnail(art, 56.dp)
            CastTitle(session, Modifier.weight(1f))
            CastPlayDisc(session.isPlaying, 46.dp, controls.onPlayPause)
            HereAndStop(controls)
        }
        CastSeekRow(session.positionMs, session.durationMs, controls.onSeekTo, Modifier.padding(horizontal = 8.dp))
    }
}

@Composable
private fun WideBar(session: CastSessionDto, art: String?, controls: CastControls, worded: Boolean, onExpand: () -> Unit) {
    val colors = KobappTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Thumbnail(art, 96.dp)
        CastTitle(session, Modifier.weight(1f))
        CastJumpButton(session, forward = false, controls.onSeekTo)
        CastPlayDisc(session.isPlaying, 46.dp, controls.onPlayPause)
        CastJumpButton(session, forward = true, controls.onSeekTo)
        CastSeekRow(session.positionMs, session.durationMs, controls.onSeekTo, Modifier.weight(1f))
        if (worded) controls.volume?.let { CastVolume(it, controls.onVolume, Modifier.width(140.dp)) }
        HereAndStop(controls, worded)
        CastTransportButton("expand", Icons.Rounded.KeyboardArrowUp, "Open cast controls", colors.textHi, 26.dp, onExpand, size = 48.dp)
    }
}

@Composable
private fun Thumbnail(art: String?, width: Dp) {
    val colors = KobappTheme.colors
    Box(Modifier.width(width).aspectRatio(4f / 3f).clip(RoundedCornerShape(8.dp)).background(colors.elev1), contentAlignment = Alignment.Center) {
        if (art != null) FadeInImage(art, contentDescription = null, modifier = Modifier.fillMaxSize())
        else Icon(Icons.Outlined.Cast, null, tint = colors.accCal, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun CastTitle(session: CastSessionDto, modifier: Modifier) {
    val type = KobappTheme.type
    Column(modifier) {
        Text(
            session.mediaTitle.ifBlank { "Now casting" }, style = type.body.copy(fontWeight = FontWeight.SemiBold),
            color = KobappTheme.colors.textHi, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        CastDeviceLine(session)
    }
}

@Composable
internal fun CastDeviceLine(session: CastSessionDto, modifier: Modifier = Modifier) {
    val tint = KobappTheme.colors.accCal
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(Icons.Outlined.Cast, null, tint = tint, modifier = Modifier.size(16.dp))
        Text(
            if (session.connecting) "Connecting to ${session.deviceName}…" else session.deviceName,
            style = KobappTheme.type.bodySm.copy(fontWeight = FontWeight.SemiBold), color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun HereAndStop(controls: CastControls, worded: Boolean = false) {
    val tint = KobappTheme.colors.textHi
    if (worded) PillButton(controls.hereLabel, controls.onPlayHere, playerColors(), rowSize(PlayerChrome.Pointer), Modifier.focusKey("here"))
    else CastTransportButton("here", Icons.Outlined.Smartphone, controls.hereLabel, tint, 22.dp, controls.onPlayHere, size = 48.dp)
    CastTransportButton("disconnect", Icons.Outlined.Stop, "Stop casting", tint, 24.dp, controls.onStop, size = 48.dp)
}

@Composable
internal fun CastPlayDisc(isPlaying: Boolean, size: Dp, onClick: () -> Unit) {
    val colors = KobappTheme.colors
    Box(
        Modifier.focusKey("playpause").size(size).tvAutoGlow(cornerRadiusDp = 999f, scale = 1.08f)
            .clip(CircleShape).background(colors.textHi).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (isPlaying) "Pause" else "Play",
            tint = colors.bg, modifier = Modifier.size(size * 0.58f),
        )
    }
}

@Composable
internal fun CastJumpButton(session: CastSessionDto, forward: Boolean, onSeekTo: (Long) -> Unit) {
    val end = session.durationMs.takeIf { it > 0 } ?: Long.MAX_VALUE
    val to = (session.positionMs + if (forward) 30_000 else -10_000).coerceIn(0, end)
    CastTransportButton(
        if (forward) "fwd30" else "back10", if (forward) Icons.Rounded.Forward30 else Icons.Rounded.Replay10,
        if (forward) "Forward 30 seconds" else "Back 10 seconds", KobappTheme.colors.textHi, 30.dp, { onSeekTo(to) }, size = 48.dp,
    )
}

@Composable
internal fun CastVolume(level: Float, onVolume: (Float) -> Unit, modifier: Modifier = Modifier) {
    val colors = KobappTheme.colors
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(Icons.AutoMirrored.Outlined.VolumeUp, null, tint = colors.textHi, modifier = Modifier.size(22.dp))
        MediaSeekBar(
            progress = { level }, onSeek = onVolume, onSeeking = onVolume, activeColor = colors.accCal,
            inactiveColor = colors.textHi.copy(alpha = 0.18f), restingHandle = true, dpadStepFraction = 0.05f,
            focusDecoration = Modifier.focusKey("volume"), description = "Volume",
        )
    }
}

@Composable
internal fun CastSeekRow(
    positionMs: Long,
    durationMs: Long,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = KobappTheme.colors
    val type = KobappTheme.type
    val progress = if (durationMs > 0) (positionMs.toFloat() / durationMs) else 0f
    // What the finger is on, which leads the receiver: a scrub is a round trip to the
    // other end of the house, and the next broadcast from it is up to five seconds away.
    var scrubFraction by remember(positionMs) { mutableStateOf<Float?>(null) }
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val shown = scrubFraction?.let { (it * durationMs).toLong() } ?: positionMs
        Text(formatTime(shown), style = type.caption, color = colors.textLo)
        // The player's own bar, so a scrub reads and behaves the same whether the
        // picture is here or across the room — including a step per D-pad press.
        MediaSeekBar(
            progress = { scrubFraction ?: progress },
            onSeek = { fraction ->
                scrubFraction = fraction
                onSeekTo((fraction * durationMs).toLong())
            },
            onSeeking = { scrubFraction = it },
            modifier = Modifier.weight(1f),
            activeColor = colors.accCal,
            inactiveColor = colors.textHi.copy(alpha = 0.18f),
            restingHandle = true,
            focusDecoration = Modifier.focusKey("seek"),
            dpadStepFraction = if (durationMs > 0) (10_000f / durationMs) else 0f,
        )
        Text(formatTime(durationMs), style = type.caption, color = colors.textLo)
    }
}

@Composable
internal fun CastTransportButton(
    key: String,
    icon: ImageVector,
    description: String,
    tint: Color,
    iconSize: Dp,
    onClick: () -> Unit,
    size: Dp = 40.dp,
) {
    Box(
        modifier = Modifier
            .focusKey(key)
            .size(size)
            .tvAutoGlow(cornerRadiusDp = 999f, scale = 1.08f)
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = tint, modifier = Modifier.size(iconSize))
    }
}
