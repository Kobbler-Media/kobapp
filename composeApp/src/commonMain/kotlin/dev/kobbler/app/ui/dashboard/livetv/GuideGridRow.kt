package dev.kobbler.app.ui.dashboard.livetv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.focusDecorated
import dev.kobbler.app.ui.components.rememberTvFocusState
import dev.kobbler.kobfocus.focusKey
import kotlin.math.roundToInt

@Immutable
internal data class GuideMetrics(
    val tv: Boolean,
    val perHour: Dp,
    val rowHeight: Dp,
    val channelWidth: Dp,
    val favWidth: Dp,
    /** The least room a cell needs before its picture fits beside its title. */
    val pictureFrom: Dp,
) {
    companion object {
        val Tv = GuideMetrics(tv = true, perHour = 285.dp, rowHeight = 62.dp, channelWidth = 126.dp, favWidth = 240.dp, pictureFrom = 188.dp)
        val Wide = GuideMetrics(tv = false, perHour = 360.dp, rowHeight = 70.dp, channelWidth = 136.dp, favWidth = 272.dp, pictureFrom = 215.dp)
    }
}

internal val GuideRowGap = 6.dp
internal val GuideCellGap = 4.dp
private val FadeWidth = 56.dp
/** How far a title pinned at the left edge stays clear of the fade's darkest part. */
private val PinnedInset = 18.dp

internal class GuideRowActions(
    val onPick: (GuideRow, GuideCell?) -> Unit,
    val onMore: (GuideRow, GuideCell?) -> Unit,
    val onOpenChannel: (GuideRow) -> Unit,
)

@Composable
internal fun GuideGridRow(
    row: GuideRow,
    grid: GuideGridState,
    metrics: GuideMetrics,
    genre: String?,
    follows: Follows,
    recordings: GuideRecordings,
    preferredEntry: Boolean,
    actions: GuideRowActions,
    onFocused: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = KobappTheme.colors
    val focus = rememberTvFocusState()
    val decorated = focusDecorated()
    val selected by remember(row, grid) { derivedStateOf { grid.selectedCell(row) } }
    val current by rememberUpdatedState(row)
    val channelPx = with(LocalDensity.current) { metrics.channelWidth.toPx() }
    fun cellAt(x: Float): GuideCell? {
        val at = grid.scale.time(x - channelPx + grid.x)
        return current.cells.getOrNull(cellIndexAt(current.cells, at))?.takeIf { at >= it.start && at < it.end }
    }
    Box(
        modifier
            .fillMaxWidth()
            .height(metrics.rowHeight)
            .focusKey(guideRowKey(row.channel.id), preferredEntry = preferredEntry)
            .guideRowFocus(
                focus = focus,
                onStep = { grid.step(row, it) },
                onOk = { actions.onPick(row, grid.selectedCell(row)) },
                onHold = { actions.onMore(row, grid.selectedCell(row)) },
                onFocused = {
                    grid.selectRow(row.channel.id)
                    onFocused()
                },
            )
            .semantics {
                contentDescription = row.channel.name
                stateDescription = selected?.title ?: NoListings
                onClick { actions.onPick(row, grid.selectedCell(row)); true }
                onLongClick { actions.onMore(row, grid.selectedCell(row)); true }
            },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .guidePointer(
                    onHold = { at -> cellAt(at.x)?.takeIf { at.x > channelPx }?.let { actions.onMore(row, it) } },
                    onTap = { at ->
                        val cell = cellAt(at.x)
                        when {
                            at.x < channelPx -> actions.onOpenChannel(row)
                            cell != null -> actions.onPick(row, cell)
                            row.cells.isEmpty() -> actions.onPick(row, null)
                        }
                    },
                )
                .pointerInput(grid) {
                    awaitPointerEventScope {
                        var over: String? = null
                        while (true) {
                            val event = awaitPointerEvent()
                            val pointer = event.changes.first()
                            if (pointer.type != PointerType.Mouse) continue
                            if (event.type == PointerEventType.Exit) {
                                over = null
                                grid.endHover()
                            } else if (event.type == PointerEventType.Move || event.type == PointerEventType.Enter) {
                                val cell = cellAt(pointer.position.x).takeIf { pointer.position.x > channelPx }
                                if (cell?.id == over && over != null) continue
                                over = cell?.id
                                if (cell != null) grid.hover { grid.select(current.channel.id, cell) } else grid.endHover()
                            }
                        }
                    }
                }
                .drawOverCells(grid, channelPx, colors.bg, colors.accLive),
        ) {
            if (row.cells.isEmpty()) {
                NoListingsCell(selected = grid.selectedRow == row.channel.id && (!metrics.tv || decorated), modifier = Modifier.padding(start = metrics.channelWidth))
            } else {
                GuideCells(row, grid, metrics, selected?.takeIf { !metrics.tv || decorated }, genre, follows, recordings)
            }
        }
        ChannelLabel(
            row.channel.name,
            row.channel.logoUrl,
            Modifier.width(metrics.channelWidth).fillMaxHeight().background(colors.bg).padding(start = 24.dp, end = 18.dp),
        )
    }
}

/** Only the cells near the screen are composed; a scroll re-places them and nothing else. */
@Composable
private fun GuideCells(
    row: GuideRow,
    grid: GuideGridState,
    metrics: GuideMetrics,
    selected: GuideCell?,
    genre: String?,
    follows: Follows,
    recordings: GuideRecordings,
) {
    val shown by remember(row.cells, grid) { derivedStateOf { grid.visible(row.cells) } }
    val density = LocalDensity.current
    val pinnedInset = with(density) { PinnedInset.toPx() }
    val gap = with(density) { GuideCellGap.roundToPx() }
    val scale = grid.scale
    val cells = shown.mapNotNull { row.cells.getOrNull(it) }
    Layout(
        content = {
            cells.forEach { cell ->
                key(cell.id) {
                    val from = maxOf(cell.start, grid.shownFrom)
                    val room = with(density) { ((cell.end - maxOf(from, cell.start)).inWholeSeconds / 3600f * metrics.perHour.value).dp } - GuideCellGap
                    GuideGridCell(
                        cell = cell,
                        clock = grid.clock,
                        metrics = metrics,
                        room = if (cell.end > from) room else 0.dp,
                        selected = cell.id == selected?.id,
                        dimmed = genre != null && !cell.isOfGenre(genre),
                        followed = follows.isFollowed(cell),
                        recording = cell.shows.any(recordings::isSet),
                        pinnedBy = { grid.x + pinnedInset - scale.x(cell.start) },
                    )
                }
            }
        },
        modifier = Modifier.fillMaxSize().padding(start = metrics.channelWidth),
    ) { measurables, constraints ->
        val placeables = measurables.mapIndexed { i, cell ->
            val width = (scale.x(cells[i].end).roundToInt() - scale.x(cells[i].start).roundToInt() - gap).coerceAtLeast(1)
            cell.measure(Constraints.fixed(width, constraints.maxHeight))
        }
        layout(constraints.maxWidth, constraints.maxHeight) {
            val x = grid.x.roundToInt()
            placeables.forEachIndexed { i, cell -> cell.place(scale.x(cells[i].start).roundToInt() - x, 0) }
        }
    }
}

internal fun GuideCell.isOfGenre(genre: String): Boolean = shows.any { show -> show.genres.any { it.equals(genre, ignoreCase = true) } }

/** The line that marks now, and the fade programmes pass under on their way behind the channel. */
private fun Modifier.drawOverCells(grid: GuideGridState, channelPx: Float, bg: Color, live: Color): Modifier = drawWithCache {
    val fade = Brush.horizontalGradient(
        0f to bg, 0.3f to bg.copy(alpha = 0.74f), 0.66f to bg.copy(alpha = 0.26f), 1f to Color.Transparent,
        startX = channelPx, endX = channelPx + FadeWidth.toPx(),
    )
    val fadeSize = Size(FadeWidth.toPx(), size.height)
    val line = Size(2.dp.toPx(), size.height + GuideRowGap.toPx())
    onDrawWithContent {
        drawContent()
        if (grid.x > 2f) drawRect(fade, Offset(channelPx, 0f), fadeSize)
        val now = channelPx + grid.scale.x(grid.clock.now) - grid.x
        if (now > channelPx) drawRect(live, Offset(now - line.width / 2, 0f), line)
    }
}

internal const val NoListings = "No listings"

@Composable
internal fun NoListingsCell(selected: Boolean, modifier: Modifier = Modifier) {
    val colors = KobappTheme.colors
    val dashed = colors.line
    val ring = colors.textHi
    Column(
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                val inset = 1.dp.toPx()
                drawRoundRect(
                    color = if (selected) ring else dashed,
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - 2 * inset, size.height - 2 * inset),
                    cornerRadius = CornerRadius(10.dp.toPx()),
                    style = if (selected) Stroke(3.dp.toPx()) else Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))),
                )
            }
            .padding(horizontal = 20.dp),
    ) {
        Text(NoListings, style = KobappTheme.type.bodySm.copy(fontWeight = FontWeight.SemiBold), color = colors.textHi, maxLines = 1)
        Text("Watch live", style = KobappTheme.type.caption, color = colors.textMd, maxLines = 1)
    }
}
