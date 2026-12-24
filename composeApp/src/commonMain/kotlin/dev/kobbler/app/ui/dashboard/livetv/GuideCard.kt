package dev.kobbler.app.ui.dashboard.livetv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.kobbler.app.theme.KobappTheme

internal val GuideCardCorner = 12.dp

/** A card of its own width, for the strips that are not laid out against the clock. */
@Composable
internal fun GuideCard(
    title: String,
    timing: AnnotatedString,
    width: Dp,
    imageUrl: String?,
    fill: Color,
    onTap: () -> Unit,
    onHold: () -> Unit,
    modifier: Modifier = Modifier,
    titleLines: Int = 2,
    followed: Boolean = false,
    recording: Boolean = false,
    ringed: Boolean = false,
    veil: () -> Float = { 0f },
    done: (() -> Float)? = null,
) {
    val colors = KobappTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .width(width)
            .fillMaxHeight()
            .guidePointer(onHold = { onHold() }, onTap = { onTap() })
            .semantics(mergeDescendants = true) {
                onClick { onTap(); true }
                onLongClick { onHold(); true }
            }
            .cardSurface(fill, colors.bg, colors.textHi, ringed, clipped = imageUrl != null, veil, done, track = colors.line, live = colors.accLive),
    ) {
        if (imageUrl != null) {
            AsyncImage(
                model = imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxHeight().aspectRatio(4f / 3f, matchHeightConstraintsFirst = true),
            )
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (followed) Box(Modifier.padding(top = 2.dp)) { FollowedStar() }
                Text(
                    title,
                    style = KobappTheme.type.bodySm.copy(fontWeight = FontWeight.SemiBold, lineHeight = 18.sp),
                    color = colors.textHi,
                    maxLines = titleLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (recording) Icon(Icons.Filled.FiberManualRecord, contentDescription = "Recording", tint = colors.err, modifier = Modifier.size(10.dp))
                Text(timing, style = KobappTheme.type.caption, color = colors.textHi.copy(alpha = 0.68f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

internal fun Modifier.cardSurface(
    fill: Color,
    bg: Color,
    ring: Color,
    ringed: Boolean,
    clipped: Boolean,
    veil: () -> Float = { 0f },
    done: (() -> Float)? = null,
    track: Color = Color.Unspecified,
    live: Color = Color.Unspecified,
): Modifier = drawWithCache {
    val corner = CornerRadius(GuideCardCorner.toPx())
    val outline = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), corner)) }
    val bar = 3.dp.toPx()
    onDrawWithContent {
        drawRoundRect(fill, cornerRadius = corner)
        if (clipped || done != null) {
            clipPath(outline) {
                this@onDrawWithContent.drawContent()
                if (done != null) {
                    drawRect(track, Offset(0f, size.height - bar), Size(size.width, bar))
                    drawRect(live, Offset(0f, size.height - bar), Size(size.width * done().coerceIn(0f, 1f), bar))
                }
            }
        } else {
            drawContent()
        }
        val covered = veil()
        if (covered > 0f) drawRoundRect(bg, cornerRadius = corner, alpha = covered)
        if (ringed) {
            drawRoundRect(
                ring,
                topLeft = Offset(bar / 2, bar / 2),
                size = Size(size.width - bar, size.height - bar),
                cornerRadius = CornerRadius(corner.x - bar / 2),
                style = Stroke(bar),
            )
        }
    }
}

/** A programme in a channel's own strip: wider for a longer one, within what still reads. */
@Composable
internal fun ProgrammeCard(
    cell: GuideCell,
    clock: GuideClock,
    followed: Boolean,
    recording: Boolean,
    dimmed: Boolean,
    ringed: Boolean,
    onTap: () -> Unit,
    onHold: () -> Unit,
) {
    val live by remember(cell, clock) { derivedStateOf { cell.isOn(clock.now) } }
    val left by remember(cell, clock) { derivedStateOf { if (live) timeUntil(cell.end, clock.now) else "" } }
    val minutes = (cell.end - cell.start).inWholeMinutes
    val pictured = cell.imageUrl != null && (live || minutes >= PicturedMinutes)
    GuideCard(
        title = cell.title,
        timing = AnnotatedString(if (live) "$left left" else if (cell.isRun) cellTiming(cell) else cell.start.localHhMm()),
        width = cardWidth(minutes, live, pictured),
        imageUrl = cell.imageUrl.takeIf { pictured },
        fill = cell.tint.surface(if (live) GuideLight.Card else GuideLight.Later),
        onTap = onTap,
        onHold = onHold,
        followed = followed,
        recording = recording,
        ringed = ringed,
        veil = { if (dimmed) 0.84f else if (cell.end <= clock.now) 0.5f else 0f },
        done = if (live) ({ ((clock.now - cell.start) / (cell.end - cell.start)).toFloat() }) else null,
    )
}

private const val PicturedMinutes = 45

private fun cardWidth(minutes: Long, live: Boolean, pictured: Boolean): Dp {
    val range = when {
        live -> 270f..300f
        pictured -> 230f..270f
        else -> 128f..200f
    }
    return (minutes * 2.6f).coerceIn(range).dp
}
