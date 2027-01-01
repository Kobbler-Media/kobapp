package dev.kobbler.app.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.StreamOption
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.player.PLAYBACK_FAILED
import dev.kobbler.app.ui.player.needsDownloading

/** What a stream is made of. One that simply plays says nothing about its state. */
@Composable
internal fun StreamSpecLine(option: StreamOption, playing: Boolean, marked: Boolean, lit: Boolean, trailing: String) {
    val colors = KobappTheme.colors
    val lo = if (lit) colors.bg.copy(alpha = 0.72f) else colors.textMd
    fun tint(color: Color) = if (lit) colors.bg else color
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 3.dp),
    ) {
        SpecBadge(option.quality.resolution ?: "SD", if (lit) colors.textHi else colors.bg, if (lit) colors.bg else colors.textHi)
        when {
            marked -> SpecBadge("Marked bad", tint(colors.err))
            playing -> SpecBadge("Playing", tint(colors.accMovies))
            option.playback == PLAYBACK_FAILED -> SpecBadge("Failed", tint(colors.err))
            option.needsDownloading -> Icon(Lucide.CloudDownload, "Needs downloading", Modifier.size(17.dp), tint = lo)
        }
        option.quality.hdr?.let { SpecBadge(it, tint(colors.action)) }
        listOfNotNull(option.quality.codec, option.quality.audio).forEach { SpecBadge(streamSpecLabel(it), lo) }
        if (option.audioLanguages.isNotEmpty()) SpecText(option.audioLanguages.joinToString(" ") { it.uppercase() }, lo)
        option.seeders?.let { Seeders(it, tint(if (it > 0) colors.ok else colors.err)) }
        if (trailing.isNotEmpty()) SpecText(trailing, lo)
    }
}

@Composable
private fun SpecBadge(text: String, color: Color, fill: Color = color.copy(alpha = 0.13f)) = Text(
    text, style = KobappTheme.type.caption.copy(fontWeight = FontWeight.SemiBold), color = color, maxLines = 1,
    modifier = Modifier.background(fill, RoundedCornerShape(5.dp)).padding(horizontal = 6.dp, vertical = 1.dp),
)

@Composable
private fun SpecText(text: String, color: Color) =
    Text(text, style = KobappTheme.type.caption, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)

@Composable
private fun Seeders(count: Int, color: Color) = Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.clearAndSetSemantics { contentDescription = if (count == 1) "1 seeder" else "$count seeders" },
) {
    Icon(Lucide.ArrowUp, null, Modifier.size(14.dp), tint = color)
    Text("$count", style = KobappTheme.type.caption.copy(fontWeight = FontWeight.SemiBold), color = color, maxLines = 1)
}

internal fun streamSpecLabel(raw: String): String = when (raw.lowercase()) {
    "avc", "h264", "h.264" -> "H.264"
    "hevc", "h265", "h.265" -> "HEVC"
    "av1", "vp9", "aac", "flac", "pcm", "mp3", "wma", "dts" -> raw.uppercase()
    "vc1" -> "VC-1"
    "mpeg2" -> "MPEG-2"
    "mpeg4" -> "MPEG-4"
    "atmos" -> "Atmos"
    "truehd" -> "TrueHD"
    "dts-x" -> "DTS:X"
    "dts-hd.ma" -> "DTS-HD MA"
    "dts-hd.hra" -> "DTS-HD HRA"
    "ddp", "eac3", "dd+" -> "DD+"
    "ac3", "dd" -> "DD"
    "opus" -> "Opus"
    "vorbis" -> "Vorbis"
    else -> raw
}
