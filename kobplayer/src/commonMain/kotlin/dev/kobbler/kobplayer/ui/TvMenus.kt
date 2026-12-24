package dev.kobbler.kobplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** A TV menu takes the controls' place: rows the remote walks sideways, over the full picture. */
@Composable
internal fun TvMenuStrip(title: String, ok: String, colors: PlayerColors, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = colors.primary, modifier = Modifier.weight(1f))
            KeyHint("OK", ok, colors)
            KeyHint("Back", "Close", colors)
        }
        content()
    }
}

@Composable
fun KeyHint(key: String, does: String, colors: PlayerColors) {
    val style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(key, style = style.copy(fontWeight = FontWeight.SemiBold), color = colors.primary)
        Text(does, style = style, color = colors.primaryFaint)
    }
}

private class Choice(val key: String, val label: String, val selected: Boolean, val pick: () -> Unit)

@Composable
private fun ChoiceLine(label: String, choices: List<Choice>, colors: PlayerColors, focus: ControlFocus, entry: Pair<Int, FocusRequester>?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = menuText(PlayerChrome.Tv), color = colors.primaryDim, modifier = Modifier.width(72.dp))
        Row(
            Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            choices.forEachIndexed { i, choice ->
                val asked = if (entry?.first == i) Modifier.focusRequester(entry.second) else Modifier
                PillButton(
                    label = choice.label, onClick = choice.pick, colors = colors, size = rowSize(PlayerChrome.Tv),
                    modifier = asked.then(focus(choice.key)).semantics { selected = choice.selected },
                    icon = Icons.Outlined.Check.takeIf { choice.selected }, described = false,
                )
            }
        }
    }
}

@Composable
internal fun TvSoundMenu(options: SoundOptions, colors: PlayerColors, focus: ControlFocus, onPicked: () -> Unit) {
    val entry = remember { FocusRequester() }
    val subtitles = buildList {
        options.onFind?.let { add(Choice("subtitles.find", FindSubtitles, false, it)) }
        add(Choice("subtitles.off", "Off", options.subtitle == null) { options.onSubtitle(null); onPicked() })
        options.subtitles.forEachIndexed { i, track ->
            add(Choice("subtitles.$i", track.label, track.id == options.subtitle?.id) { options.onSubtitle(track); onPicked() })
        }
    }
    // Off is on already, so the first press would be spent getting past it.
    val opensOn = remember {
        val off = subtitles.indexOfFirst { it.key == "subtitles.off" }
        if (options.subtitle == null) minOf(off + 1, subtitles.lastIndex) else subtitles.indexOfFirst { it.selected }.coerceAtLeast(0)
    }
    TvMenuStrip("Subtitles and sound", "Choose", colors) {
        if (options.hasSubtitles) ChoiceLine("Subtitles", subtitles, colors, focus, opensOn to entry)
        if (options.sounds.size > 1) {
            val sounds = options.sounds.mapIndexed { i, track ->
                Choice("audio.$i", track.label, track.id == options.sound?.id) { options.onSound(track); onPicked() }
            }
            ChoiceLine("Sound", sounds, colors, focus, (sounds.indexOfFirst { it.selected }.coerceAtLeast(0) to entry).takeIf { !options.hasSubtitles })
        }
        options.evenVolume?.let { even ->
            val choices = listOf(
                Choice("volume.made", "As made", !even.on) { even.onChange(false) },
                Choice("volume.even", "Evened out", even.on) { even.onChange(true) },
            )
            ChoiceLine("Volume", choices, colors, focus, (choices.indexOfFirst { it.selected } to entry).takeIf { !options.hasSubtitles && options.sounds.size <= 1 })
        }
    }
    FocusOnOpen(entry)
}

@Composable
internal fun TvPictureMenu(options: PictureOptions, colors: PlayerColors, focus: ControlFocus) {
    val entry = remember { FocusRequester() }
    TvMenuStrip(options.title, "Choose", colors) {
        val speed = options.speed
        if (speed != null) {
            val opensOn = remember { PlaybackSpeeds.indexOf(speed).coerceAtLeast(0) }
            ChoiceLine("Speed", PlaybackSpeeds.map { step -> Choice("speed.$step", speedLabel(step), step == speed) { options.onSpeed(step) } }, colors, focus, opensOn to entry)
        }
        val shapes = options.shapes - PictureShape.Auto
        val opensOnShape = remember { shapes.indexOf(options.shape).coerceAtLeast(0) }
        ChoiceLine("Shape", shapes.map { shape -> Choice("shape.${shape.name}", shape.label, shape == options.shape) { options.onShape(shape) } }, colors, focus, (opensOnShape to entry).takeIf { speed == null })
        options.trimBars?.let { trim ->
            ChoiceLine(
                "Black bars",
                listOf(
                    Choice("shape.leave", "Leave", !trim.on) { trim.onChange(false) },
                    Choice("shape.trim", "Trim on all videos", trim.on) { trim.onChange(true) },
                ),
                colors, focus, null,
            )
        }
    }
    FocusOnOpen(entry)
}

@Composable
internal fun TvMoreMenu(items: List<MoreItem>, playing: String?, colors: PlayerColors, focus: ControlFocus) {
    val entry = remember { FocusRequester() }
    TvMenuStrip("More", "Choose", colors) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items.forEachIndexed { i, item ->
                val lit = rememberLit()
                val content = if (lit.focused) colors.onPrimary else colors.primary
                Column(
                    Modifier
                        .then(if (i == 0) Modifier.focusRequester(entry) else Modifier)
                        .then(focus("more.${item.key}"))
                        .widthIn(min = 150.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (lit.focused) colors.primary else colors.soft)
                        .press(lit, item.enabled, onClick = item.onClick)
                        .semantics { contentDescription = item.label }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Text(item.label, style = menuText(PlayerChrome.Tv).copy(fontSize = 12.sp), color = content.copy(alpha = 0.72f))
                    Text(item.value, style = menuText(PlayerChrome.Tv).copy(fontWeight = FontWeight.SemiBold), color = content)
                }
            }
            playing?.let { PlayingLine(it, colors, Modifier.padding(start = 8.dp)) }
        }
    }
    FocusOnOpen(entry)
}
