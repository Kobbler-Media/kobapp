package dev.kobbler.kobplayer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun DesktopSoundMenu(options: SoundOptions, colors: PlayerColors, focus: ControlFocus) {
    val both = options.hasSubtitles && (options.sounds.size > 1 || options.evenVolume != null)
    Row(Modifier.width(if (both) 560.dp else 320.dp).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (options.hasSubtitles) {
            Column(Modifier.weight(1.25f).verticalScroll(rememberScrollState())) {
                MenuHeading("Subtitles", colors)
                OptionRow("Off", options.subtitle == null, colors, { options.onSubtitle(null) }, focus("subtitles.off"), 44.dp)
                options.subtitles.forEachIndexed { i, track ->
                    OptionRow(track.label, track.id == options.subtitle?.id, colors, { options.onSubtitle(track) }, focus("subtitles.$i"), 44.dp)
                }
                options.onFind?.let { find -> OptionRow(FindSubtitles, false, colors, find, focus("subtitles.find"), 44.dp) }
                if (options.subtitle != null) options.timing?.let { TimingRow(it, colors) }
            }
        }
        if (options.sounds.size > 1 || options.evenVolume != null) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                MenuHeading("Sound", colors)
                options.sounds.forEachIndexed { i, track ->
                    OptionRow(track.label, track.id == options.sound?.id, colors, { options.onSound(track) }, focus("audio.$i"), 44.dp)
                }
                options.evenVolume?.let { ToggleRow(EvenVolumeLabel, "Quiet talk up, loud bangs down", it, colors, focus("volume.even")) }
            }
        }
    }
}

internal const val FindSubtitles = "Find subtitles…"

@Composable
internal fun DesktopPictureMenu(options: PictureOptions, colors: PlayerColors, focus: ControlFocus) {
    Column(Modifier.width(380.dp).padding(4.dp).verticalScroll(rememberScrollState())) {
        options.speed?.let { speed ->
            MenuHeading("Speed", colors)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (step in PlaybackSpeeds) SegmentButton(speedLabel(step), step == speed, colors, 44.dp, focus("speed.$step")) { options.onSpeed(step) }
            }
        }
        MenuHeading("Shape", colors)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (shape in options.shapes) SegmentButton(shape.label, shape == options.shape, colors, 44.dp, focus("shape.${shape.name}")) { options.onShape(shape) }
        }
        options.trimBars?.let {
            Spacer(Modifier.height(6.dp))
            ToggleRow(TrimBarsLabel, "Stays on for this device. Each video is measured on its own.", it, colors, focus("shape.trim"))
        }
    }
}

@Composable
internal fun DesktopMoreMenu(items: List<MoreItem>, playing: String?, colors: PlayerColors, focus: ControlFocus) {
    Column(Modifier.width(360.dp).padding(4.dp)) {
        for (item in items) MoreRow(item, colors, focus("more.${item.key}"))
        playing?.let { PlayingLine(it, colors, Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) }
    }
}
