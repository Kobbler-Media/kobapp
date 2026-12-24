package dev.kobbler.kobplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.heading
import coil3.compose.AsyncImage

/**
 * What the player chrome keeps clear of: system bars and a cutout, deliberately not
 * [safeDrawing].
 *
 * safeDrawing folds in the IME, and the transport is anchored to the bottom edge, so an
 * IME inset lands on it whole. A keyboard opened on some other screen — the guide's
 * search field is the one that does it — leaves an inset behind that the player then
 * treats as furniture to avoid, and the bar sits a third of the way up the picture with
 * the film still playing underneath it.
 *
 * Mirrored, so the chrome sits the same distance in from opposite edges: a phone held
 * with its cutout at the top pushed the title bar down by the notch while the transport
 * sat flush on the bottom edge, which reads as off-centre.
 */
internal val playerChromeInsets: WindowInsets
    @Composable
    get() = WindowInsets.systemBars.union(WindowInsets.displayCutout).mirrored()

@Composable
private fun titleStyle(size: androidx.compose.ui.unit.TextUnit, line: Float = 1.1f) =
    MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold, fontSize = size, lineHeight = size * line, letterSpacing = 0.sp)

@Composable
private fun HeadingLine(heading: PlayerHeading, chrome: PlayerChrome, colors: PlayerColors) {
    val style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium, fontSize = if (chrome == PlayerChrome.Tv) 13.5.sp else 15.sp)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (heading.logoUrl != null) AsyncImage(heading.logoUrl, heading.name, contentScale = ContentScale.Fit, alignment = Alignment.CenterStart, modifier = Modifier.height(24.dp).widthIn(max = 80.dp))
        else heading.name?.let { Text(it, style = style.copy(fontWeight = FontWeight.SemiBold), color = colors.primary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)) }
        heading.note?.let { Text(it, style = style, color = colors.primaryDim, maxLines = 1) }
        heading.recording?.let { RecordingNote(it, style, colors) }
    }
}

@Composable
private fun RecordingNote(text: String, style: TextStyle, colors: PlayerColors) =
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(9.dp).background(colors.alert, CircleShape))
        Text(text, style = style.copy(fontWeight = FontWeight.SemiBold), color = colors.alert, maxLines = 1)
    }

/** Whose show, what it is, and what comes after, bottom left of a desktop or a TV. [prompt] sits at its right. */
@Composable
internal fun InfoBlock(
    title: String,
    subtitle: String?,
    aside: String?,
    heading: PlayerHeading?,
    chrome: PlayerChrome,
    colors: PlayerColors,
    prompt: (@Composable () -> Unit)?,
) {
    val tv = chrome == PlayerChrome.Tv
    val meta = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium, fontSize = if (tv) 13.5.sp else 15.sp)
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        Column(Modifier.weight(1f)) {
            heading?.let { HeadingLine(it, chrome, colors) }
            Text(
                title,
                style = titleStyle(if (tv) 32.sp else 36.sp),
                color = colors.primary, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp).widthIn(max = 780.dp).semantics { heading() },
            )
        }
        prompt?.invoke()
    }
    if (subtitle != null || aside != null) {
        Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Text(subtitle.orEmpty(), style = meta, color = colors.primaryDim, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (aside != null) Text(aside, style = meta, color = colors.primaryDim, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 460.dp))
        }
    }
}

/** The same facts on a phone: one line of title beside Back, one line of the rest. */
@Composable
internal fun PhoneTitle(title: String, subtitle: String?, aside: String?, heading: PlayerHeading?, colors: PlayerColors, modifier: Modifier) {
    val style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium, fontSize = 13.sp)
    Column(modifier) {
        Text(title, style = titleStyle(18.sp, 1.2f), color = colors.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (heading?.logoUrl != null) AsyncImage(heading.logoUrl, heading.name, contentScale = ContentScale.Fit, modifier = Modifier.height(16.dp).widthIn(max = 52.dp))
            heading?.recording?.let { RecordingNote("Recording", style, colors) }
            val rest = listOfNotNull(heading?.name.takeIf { heading?.logoUrl == null }, heading?.note, subtitle, aside).joinToString(" · ")
            if (rest.isNotEmpty()) Text(rest, style = style, color = colors.primaryDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun Notice(text: String, colors: PlayerColors) = Text(
    text,
    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
    color = colors.primary,
    modifier = Modifier.padding(vertical = 4.dp).background(colors.raised, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 7.dp),
)
