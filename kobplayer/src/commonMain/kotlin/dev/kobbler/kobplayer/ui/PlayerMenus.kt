package dev.kobbler.kobplayer.ui

import androidx.compose.runtime.getValue
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.kobbler.kobplayer.TrackInfo

/** Everything "Subtitles and sound" can change. */
internal class SoundOptions(
    val subtitles: List<TrackInfo>,
    val subtitle: TrackInfo?,
    val onSubtitle: (TrackInfo?) -> Unit,
    val onFind: (() -> Unit)?,
    val timing: SubtitleTiming?,
    val sounds: List<TrackInfo>,
    val sound: TrackInfo?,
    val onSound: (TrackInfo?) -> Unit,
    val evenVolume: MenuToggle?,
) {
    val hasSubtitles get() = subtitles.isNotEmpty() || onFind != null
    val any get() = hasSubtitles || sounds.size > 1 || evenVolume != null
}

/** Everything "Speed and picture" can change. [speed] is null on live, which plays at its own. */
internal class PictureOptions(
    val speed: Float?,
    val onSpeed: (Float) -> Unit,
    val shapes: List<PictureShape>,
    val shape: PictureShape,
    val onShape: (PictureShape) -> Unit,
    val trimBars: MenuToggle?,
) {
    val title get() = if (speed == null) "Picture" else "Speed and picture"
}

internal val PlaybackSpeeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

internal fun speedLabel(speed: Float): String = (if (speed % 1f == 0f) speed.toInt().toString() else speed.toString()) + "x"

internal const val EvenVolumeLabel = "Even out volume"
internal const val TrimBarsLabel = "Trim black bars on all videos"
internal const val SubtitleStepMs = 100L

internal fun timingLabel(offsetMs: Long): String {
    val tenths = kotlin.math.abs(offsetMs) / 100
    val sign = if (offsetMs > 0) "+" else if (offsetMs < 0) "-" else ""
    return "$sign${tenths / 10}.${tenths % 10} s"
}

/**
 * Top to bottom, for a list read from the thumb up: the first two tracks end up lowest, and the
 * one in use lowest of all.
 */
internal fun fromThumbUp(tracks: List<TrackInfo>, inUse: String?): List<TrackInfo> {
    val ordered = tracks.drop(2) + tracks.take(2).reversed()
    val current = ordered.firstOrNull { it.id == inUse } ?: return ordered
    return ordered - current + current
}

@Composable
fun menuText(chrome: PlayerChrome): TextStyle =
    MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium, fontSize = if (chrome == PlayerChrome.Tv) 13.5.sp else 15.sp, lineHeight = 18.sp)

/** One choice of a list; the chosen one carries a tick. */
@Composable
fun OptionRow(
    label: String,
    selected: Boolean,
    colors: PlayerColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    minHeight: Dp = 48.dp,
) {
    val lit = rememberLit()
    val content = if (lit.focused) colors.onPrimary else colors.primary
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .clip(RoundedCornerShape(10.dp))
            .background(if (lit.focused) colors.primary else if (selected || lit.hovered) colors.soft else Color.Transparent)
            .press(lit, role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(20.dp)) {
            if (selected) Icon(Icons.Outlined.Check, null, tint = if (lit.focused) content else colors.accent, modifier = Modifier.size(20.dp))
        }
        Text(label, style = menuText(PlayerChrome.Touch), color = content, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun ToggleRow(label: String, detail: String?, toggle: MenuToggle, colors: PlayerColors, modifier: Modifier = Modifier) {
    val lit = rememberLit()
    val content = if (lit.focused) colors.onPrimary else colors.primary
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (lit.focused) colors.primary else if (lit.hovered) colors.soft else Color.Transparent)
            .press(lit, role = Role.Switch) { toggle.onChange(!toggle.on) }
            .semantics { toggleableState = if (toggle.on) ToggleableState.On else ToggleableState.Off }
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = menuText(PlayerChrome.Touch), color = content)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = content.copy(alpha = 0.66f))
        }
        Box(
            Modifier.size(44.dp, 26.dp).clip(RoundedCornerShape(50)).background(if (toggle.on) colors.accent else content.copy(alpha = 0.3f)).padding(3.dp),
            contentAlignment = if (toggle.on) Alignment.CenterEnd else Alignment.CenterStart,
        ) { Box(Modifier.size(20.dp).clip(CircleShape).background(if (toggle.on) colors.onPrimary else colors.primary)) }
    }
}

/** Choices side by side, all in view. */
@Composable
internal fun RowScope.SegmentButton(label: String, selected: Boolean, colors: PlayerColors, height: Dp, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val lit = rememberLit()
    val white = selected || lit.focused
    Box(
        modifier
            .weight(1f)
            .height(height)
            .clip(RoundedCornerShape(10.dp))
            .background(if (white) colors.primary else if (lit.hovered) colors.primary.copy(alpha = 0.22f) else colors.soft)
            .press(lit, role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = menuText(PlayerChrome.Touch).copy(fontWeight = FontWeight.SemiBold), color = if (white) colors.onPrimary else colors.primary, maxLines = 1)
    }
}

@Composable
fun MenuHeading(text: String, colors: PlayerColors, modifier: Modifier = Modifier) = Text(
    text,
    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    color = colors.primaryDim,
    modifier = modifier.padding(horizontal = 10.dp, vertical = 6.dp),
)

@Composable
internal fun TimingRow(timing: SubtitleTiming, colors: PlayerColors) {
    Row(Modifier.fillMaxWidth().padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Timing", style = menuText(PlayerChrome.Touch), color = colors.primaryDim, modifier = Modifier.weight(1f))
        RoundButton("Subtitles earlier", Icons.Outlined.Remove, { timing.onChange(timing.offsetMs - SubtitleStepMs) }, colors, 48.dp, 20.dp)
        Text(timingLabel(timing.offsetMs), style = menuText(PlayerChrome.Touch), color = colors.primary)
        RoundButton("Subtitles later", Icons.Outlined.Add, { timing.onChange(timing.offsetMs + SubtitleStepMs) }, colors, 48.dp, 20.dp)
    }
}

@Composable
internal fun PlayingLine(text: String, colors: PlayerColors, modifier: Modifier = Modifier) = Text(
    "Playing: $text",
    style = MaterialTheme.typography.bodySmall,
    color = colors.primaryFaint,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier = modifier,
)

@Composable
internal fun MoreRow(item: MoreItem, colors: PlayerColors, modifier: Modifier = Modifier) {
    val lit = rememberLit()
    val content = if (lit.focused) colors.onPrimary else colors.primary
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (lit.focused) colors.primary else if (lit.hovered) colors.soft else Color.Transparent)
            .press(lit, item.enabled, onClick = item.onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(item.label, style = menuText(PlayerChrome.Touch), color = content, modifier = Modifier.weight(1f))
        Text(item.value, style = menuText(PlayerChrome.Touch).copy(fontWeight = FontWeight.SemiBold), color = content, maxLines = 1)
    }
}

/**
 * Stands [content] on top of the button at [anchor], over its middle where the screen allows. The
 * button itself is drawn by the row beneath and never moves.
 */
@Composable
internal fun AboveButton(anchor: Rect, gutter: Dp, colors: PlayerColors, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(
        content = {
            Box(
                Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(colors.menuBackground)
                    // A press between two choices is not a press on the picture, which closes the menu.
                    .pointerInput(Unit) { detectTapGestures {} }
                    .padding(6.dp),
            ) { content() }
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val clear = 8.dp.roundToPx()
        val margin = gutter.roundToPx()
        val top = anchor.top.toInt()
        val panel = measurables.single().measure(
            Constraints(maxWidth = (constraints.maxWidth - 2 * clear).coerceAtLeast(0), maxHeight = (top - 2 * clear).coerceAtLeast(0)),
        )
        val rightMost = constraints.maxWidth - maxOf(clear, margin - 12.dp.roundToPx()) - panel.width
        val x = (anchor.center.x.toInt() - panel.width / 2).coerceIn(minOf(margin, rightMost.coerceAtLeast(0)), maxOf(margin, rightMost))
        layout(constraints.maxWidth, constraints.maxHeight) { panel.place(x.coerceAtMost(rightMost.coerceAtLeast(0)), top - clear - panel.height) }
    }
}

/** Asks until it lands: a request made before its target is laid out is dropped without complaint. */
@Composable
internal fun FocusOnOpen(target: FocusRequester, enabled: Boolean = true) {
    LaunchedEffect(Unit) {
        if (!enabled) return@LaunchedEffect
        repeat(8) {
            withFrameNanos { }
            if (runCatching { target.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
        }
    }
}
