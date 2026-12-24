package dev.kobbler.app.ui.dashboard.livetv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.kobbler.app.theme.KobappTheme
import kotlin.math.roundToInt

private val TextInset = 14.dp
private val LeastTextRoom = 40.dp
private const val PastVeil = 0.55f
private const val DimVeil = 0.84f
private const val LaterPictureVeil = 0.28f

/**
 * A programme in the grid. Everything here is drawn straight into the row: a clip, alpha or
 * layer modifier would cost a compositor layer per cell, and there are dozens on screen.
 */
@Composable
internal fun GuideGridCell(
    cell: GuideCell,
    clock: GuideClock,
    metrics: GuideMetrics,
    room: Dp,
    selected: Boolean,
    dimmed: Boolean,
    followed: Boolean,
    recording: Boolean,
    pinnedBy: () -> Float,
    modifier: Modifier = Modifier,
) {
    val picture = cell.imageUrl?.takeIf { room > metrics.pictureFrom }
    Layout(
        content = {
            if (picture != null) CellPicture(picture, darkened = { !selected && !cell.isOn(clock.now) })
            if (room > LeastTextRoom) CellText(cell, cellTiming(cell), followed, recording)
        },
        modifier = modifier
            .semantics(mergeDescendants = true) {}
            .cellSurface(cell, clock, selected, dimmed, KobappTheme.colors.bg, KobappTheme.colors.textHi),
    ) { measurables, constraints ->
        val height = constraints.maxHeight
        val pictureWidth = if (picture != null) height * 16 / 9 else 0
        val inset = TextInset.roundToPx()
        val textRoom = (minOf(room.roundToPx(), constraints.maxWidth) - pictureWidth - 2 * inset).coerceAtLeast(0)
        val art = if (picture != null) measurables[0].measure(Constraints.fixed(pictureWidth, height)) else null
        val text = measurables.getOrNull(if (picture != null) 1 else 0)?.measure(Constraints(maxWidth = textRoom, maxHeight = height))
        val content = pictureWidth + (text?.width ?: 0) + 2 * inset
        layout(constraints.maxWidth, height) {
            val pinned = pinnedBy().roundToInt().coerceIn(0, (constraints.maxWidth - content).coerceAtLeast(0))
            art?.place(pinned, 0)
            text?.place(pinned + pictureWidth + inset, (height - text.height) / 2)
        }
    }
}

internal fun cellTiming(cell: GuideCell): String {
    val start = cell.start.localHhMm()
    return when {
        cell.isRun -> "$start, ${cell.shows.size} short shows"
        else -> listOfNotNull(start, cell.shows.first().episode).joinToString(" · ")
    }
}

@Composable
private fun CellText(cell: GuideCell, timing: String, followed: Boolean, recording: Boolean) {
    val colors = KobappTheme.colors
    Column {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            if (followed) FollowedStar()
            Text(cell.title, style = KobappTheme.type.bodySm.copy(fontWeight = FontWeight.SemiBold), color = colors.textHi, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            if (recording) Icon(Icons.Filled.FiberManualRecord, contentDescription = "Recording", tint = colors.err, modifier = Modifier.size(10.dp))
            Text(timing, style = KobappTheme.type.caption, color = colors.textHi.copy(alpha = 0.68f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun FollowedStar(size: Dp = 14.dp) {
    Icon(Icons.Filled.Star, contentDescription = "Followed", tint = KobappTheme.colors.action, modifier = Modifier.size(size))
}

@Composable
private fun CellPicture(url: String, darkened: () -> Boolean) {
    AsyncImage(
        model = url,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        clipToBounds = false,
        modifier = Modifier.drawWithCache {
            onDrawWithContent {
                clipRect { this@onDrawWithContent.drawContent() }
                if (darkened()) drawRect(Color.Black, alpha = LaterPictureVeil)
            }
        },
    )
}

private fun Modifier.cellSurface(cell: GuideCell, clock: GuideClock, selected: Boolean, dimmed: Boolean, bg: Color, ring: Color): Modifier = drawWithCache {
    val corner = CornerRadius(10.dp.toPx())
    val outline = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), corner)) }
    val stroke = 3.dp.toPx()
    val later = cell.tint.surface(GuideLight.Later)
    val onNow = cell.tint.surface(GuideLight.OnNow)
    val watched = cell.tint.surface(GuideLight.Watched)
    val picked = cell.tint.surface(GuideLight.Selected)
    onDrawWithContent {
        val now = clock.now
        val live = cell.isOn(now)
        when {
            selected -> drawRoundRect(picked, cornerRadius = corner)
            live -> {
                drawRoundRect(onNow, cornerRadius = corner)
                val done = ((now - cell.start) / (cell.end - cell.start)).toFloat()
                clipRect(right = size.width * done) { drawRoundRect(watched, cornerRadius = corner) }
            }
            else -> drawRoundRect(later, cornerRadius = corner)
        }
        if (cell.imageUrl != null) clipPath(outline) { this@onDrawWithContent.drawContent() } else drawContent()
        val veil = when {
            selected -> 0f
            dimmed -> DimVeil
            cell.end <= now -> PastVeil
            else -> 0f
        }
        if (veil > 0f) drawRoundRect(bg, cornerRadius = corner, alpha = veil)
        if (selected) {
            drawRoundRect(
                ring,
                topLeft = Offset(stroke / 2, stroke / 2),
                size = Size(size.width - stroke, size.height - stroke),
                cornerRadius = CornerRadius(corner.x - stroke / 2),
                style = Stroke(stroke),
            )
        }
    }
}
