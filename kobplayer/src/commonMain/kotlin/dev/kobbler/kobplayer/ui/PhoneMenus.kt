package dev.kobbler.kobplayer.ui

import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** The phone's menus, written from the bottom up: what is likeliest sits next to the thumb. */
@Composable
internal fun PhoneSoundMenu(options: SoundOptions, colors: PlayerColors) {
    val inUse = remember { options.subtitle?.id to options.sound?.id }
    val headingHeight = if (options.onFind != null) 48.dp else 36.dp
    Row(Modifier.width(if (options.hasSubtitles) 404.dp else 212.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
        if (options.sounds.size > 1 || options.evenVolume != null) {
            Column(Modifier.weight(1f)) {
                Box(Modifier.height(headingHeight), contentAlignment = Alignment.CenterStart) { MenuHeading("Sound", colors) }
                options.evenVolume?.let { ToggleRow(EvenVolumeLabel, null, it, colors) }
                ThumbList {
                    for (track in fromThumbUp(options.sounds, inUse.second)) {
                        OptionRow(track.label, track.id == options.sound?.id, colors, { options.onSound(track) })
                    }
                }
            }
        }
        if (options.hasSubtitles) {
            Column(Modifier.width(212.dp)) {
                Row(Modifier.height(headingHeight), verticalAlignment = Alignment.CenterVertically) {
                    MenuHeading("Subtitles", colors, Modifier.weight(1f))
                    options.onFind?.let { find ->
                        val lit = rememberLit()
                        Box(Modifier.height(48.dp).clip(RoundedCornerShape(10.dp)).press(lit, onClick = find).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                            Text("Find more", style = menuText(PlayerChrome.Touch).copy(fontWeight = FontWeight.SemiBold), color = colors.accent)
                        }
                    }
                }
                ThumbList {
                    for (track in fromThumbUp(options.subtitles, inUse.first)) {
                        OptionRow(track.label, track.id == options.subtitle?.id, colors, { options.onSubtitle(track) })
                    }
                }
                if (options.subtitle != null) options.timing?.let { TimingRow(it, colors) }
                OptionRow("Off", options.subtitle == null, colors, { options.onSubtitle(null) })
            }
        }
    }
}

/** Opens at its foot, by the thumb, and scrolls up from there. */
@Composable
private fun ColumnScope.ThumbList(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState(Int.MAX_VALUE)), content = content)

@Composable
internal fun PhonePictureMenu(options: PictureOptions, colors: PlayerColors) {
    val speed = options.speed
    Column(Modifier.width(if (speed == null) 224.dp else 324.dp).verticalScroll(rememberScrollState(Int.MAX_VALUE))) {
        options.trimBars?.let { ToggleRow(TrimBarsLabel, null, it, colors) }
        MenuHeading("Shape", colors)
        val shapes = if (speed == null && options.shapes.size == 4) {
            listOf(listOf(PictureShape.Auto, PictureShape.Stretch), listOf(PictureShape.Fit, PictureShape.Fill))
        } else listOf(options.shapes)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (line in shapes) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (shape in line) SegmentButton(shape.label, shape == options.shape, colors, 48.dp) { options.onShape(shape) }
                }
            }
        }
        if (speed != null) {
            MenuHeading("Speed", colors)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (step in PlaybackSpeeds) SegmentButton(speedLabel(step), step == speed, colors, 48.dp) { options.onSpeed(step) }
            }
        }
    }
}

@Composable
internal fun PhoneMoreMenu(items: List<MoreItem>, playing: String?, colors: PlayerColors) {
    Column(Modifier.width(300.dp).verticalScroll(rememberScrollState(Int.MAX_VALUE))) {
        playing?.let { PlayingLine(it, colors, Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) }
        for (item in items.asReversed()) MoreRow(item, colors)
    }
}
