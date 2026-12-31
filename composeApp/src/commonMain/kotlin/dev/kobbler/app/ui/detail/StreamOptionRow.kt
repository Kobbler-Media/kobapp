package dev.kobbler.app.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.StreamOption
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.components.rememberTvFocusState
import dev.kobbler.app.ui.components.tvClickable
import dev.kobbler.app.ui.player.PLAYBACK_FAILED
import dev.kobbler.app.ui.player.isInstant
import dev.kobbler.app.ui.player.playerColors
import dev.kobbler.kobfocus.LocalFocusVisibility
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.focusKeyGroup
import dev.kobbler.kobplayer.ui.RoundButton

@Composable
internal fun StreamOptionRow(
    option: StreamOption,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    copies: Int = 0,
    playing: Boolean = false,
    marked: Boolean = option.reportedBad,
    onFlag: (() -> Unit)? = null,
) {
    val colors = KobappTheme.colors
    val compact = LocalFormFactor.current == FormFactor.Phone
    val focus = rememberTvFocusState()
    val lit = focus.isFocused && LocalFocusVisibility.current.visible
    var whole by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    val hi = if (lit) colors.bg else colors.textHi
    val lo = if (lit) colors.bg.copy(alpha = 0.72f) else colors.textMd
    val size = formatFileSize(option.size).ifEmpty { null }
    val source = if (copies > 0) "${sourceName(option)} +$copies" else sourceName(option)

    // The flag sits beside the row's own focus target, not inside it: a focusable
    // ancestor swallows a D-pad press aimed at its descendants.
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().focusKeyGroup("row.${option.id}").focusGroup().clip(shape)
            .background(if (playing) colors.accMovies.copy(alpha = 0.22f) else Color.Transparent),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 14.dp),
            modifier = modifier.weight(1f).clip(shape).background(if (lit) colors.textHi else Color.Transparent)
                .pointerHoverIcon(PointerIcon.Hand)
                .tvClickable(focus, onLongClick = { whole = !whole }, onClick = onSelect)
                .alpha(if (marked) 0.55f else 1f)
                .heightIn(min = 48.dp)
                .padding(horizontal = 9.dp, vertical = 6.dp),
        ) {
            Text(
                option.quality.resolution ?: "SD", style = KobappTheme.type.bodySm.copy(fontWeight = FontWeight.SemiBold), color = hi, maxLines = 1,
                modifier = Modifier.width(if (compact) 46.dp else 54.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    option.releaseTitle,
                    style = KobappTheme.type.bodySm.copy(fontWeight = FontWeight.SemiBold, textDecoration = if (marked) TextDecoration.LineThrough else null), color = hi,
                    maxLines = if (whole) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis,
                )
                packFileName(option)?.let { Text("File: $it", style = KobappTheme.type.caption, color = lo, maxLines = if (whole) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis) }
                val specs = listOfNotNull(
                    listOfNotNull(option.quality.hdr, option.quality.codec, option.quality.audio).joinToString(", ", transform = ::streamSpecLabel).ifEmpty { null },
                    option.audioLanguages.joinToString(" ") { it.uppercase() }.ifEmpty { null },
                    option.seeders?.let { if (it == 1) "1 seeder" else "$it seeders" },
                    size.takeIf { compact },
                    source.takeIf { compact },
                )
                if (specs.isNotEmpty()) Text(specs.joinToString(" · "), style = KobappTheme.type.caption, color = lo, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!compact) Column(horizontalAlignment = Alignment.End, modifier = Modifier.widthIn(max = 130.dp)) {
                size?.let { Text(it, style = KobappTheme.type.bodySm.copy(fontWeight = FontWeight.SemiBold), color = hi, maxLines = 1) }
                Text(source, style = KobappTheme.type.caption, color = lo, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val (state, tint) = when {
                marked -> "Marked bad" to colors.err
                playing -> "Playing" to colors.accMovies
                option.playback == PLAYBACK_FAILED -> "Failed" to colors.textLo
                option.isInstant -> "Ready" to colors.ok
                else -> "Not ready" to colors.textLo
            }
            Text(
                state, style = KobappTheme.type.bodySm.copy(fontWeight = FontWeight.SemiBold), color = if (lit) colors.bg else tint, maxLines = 1, textAlign = TextAlign.End,
                modifier = Modifier.widthIn(min = if (compact) 48.dp else 70.dp),
            )
        }
        if (onFlag != null && option.releaseKey != null) {
            val end = Modifier.focusKey("report")
            if (marked) RoundButton("Undo report", Icons.AutoMirrored.Outlined.Undo, onFlag, playerColors(), 48.dp, 20.dp, end, named = true)
            else RoundButton("Report bad copy", Icons.Outlined.Flag, onFlag, playerColors(), 48.dp, 20.dp, end, tint = colors.textLo, named = true)
        }
    }
}

internal fun streamSpecLabel(raw: String): String = when (raw.lowercase()) {
    "avc", "h264", "h.264" -> "H.264"
    "hevc", "h265", "h.265" -> "HEVC"
    "av1" -> "AV1"
    "ddp", "eac3", "dd+" -> "DD+"
    "ac3", "dd" -> "DD"
    "truehd" -> "TrueHD"
    "dts" -> "DTS"
    "aac" -> "AAC"
    "flac" -> "FLAC"
    else -> raw
}

internal fun debridServiceName(raw: String): String = when (raw.lowercase()) {
    "real_debrid", "realdebrid" -> "Real-Debrid"
    "all_debrid", "alldebrid" -> "AllDebrid"
    "debrid_link", "debridlink" -> "Debrid-Link"
    "premiumize" -> "Premiumize"
    "torbox" -> "TorBox"
    else -> raw.split('_').joinToString(" ") { it.replaceFirstChar(Char::uppercase) }
}

private fun sourceName(option: StreamOption): String {
    val indexer = sourceLabel(option.indexer) ?: option.indexer.takeIf { it.isNotBlank() }
    return when {
        option.sourceType == "usenet" -> listOfNotNull("Usenet", indexer).joinToString(" · ")
        indexer != null -> indexer
        else -> "Torrent"
    }
}

// A season pack's release name says nothing about which episode plays; the file does.
private fun packFileName(option: StreamOption): String? =
    option.fileName?.takeUnless { option.releaseTitle.startsWith(it.substringBeforeLast('.')) }

private fun sourceLabel(indexer: String): String? {
    if (!indexer.startsWith("hash_index:")) return null
    return when (val source = indexer.removePrefix("hash_index:")) {
        "rarbg_dump" -> "RARBG"
        "tpb" -> "TPB"
        "dmm" -> "DMM"
        "stremthru" -> "StremThru"
        "torrentio" -> "Torrentio"
        "eztv" -> "EZTV"
        "dht" -> "DHT"
        "rss" -> "RSS"
        "live_search" -> "Live"
        else -> source
    }
}

private fun formatFileSize(bytes: Long): String {
    if (bytes <= 0) return ""
    val gb = bytes / (1024.0 * 1024.0 * 1024.0)
    return if (gb >= 1.0) {
        val rounded = (gb * 10).toLong() / 10.0
        "$rounded GB"
    } else {
        val mb = (bytes / (1024.0 * 1024.0)).toLong()
        "$mb MB"
    }
}
