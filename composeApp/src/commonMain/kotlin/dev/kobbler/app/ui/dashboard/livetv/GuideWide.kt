package dev.kobbler.app.ui.dashboard.livetv

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.LocalTopChromeOverlap
import dev.kobbler.app.ui.components.EmptyState
import dev.kobbler.app.ui.components.focusDecorated
import dev.kobbler.app.ui.dashboard.home.shiftWheelScrolls
import dev.kobbler.app.ui.growsUnderTopChrome
import dev.kobbler.kobfocus.focusReveal
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.selects.select

private val RulerHeight = 32.dp

/** Desktop and TV: the selected programme large, over channels laid out against one clock. */
@Composable
internal fun GuideWide(
    model: GuideModel,
    listState: LazyListState,
    entryChannel: String?,
    gutter: Dp,
    notice: (@Composable () -> Unit)?,
    header: @Composable () -> Unit,
    chips: @Composable (onJump: (Instant?) -> Unit, onPickTime: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tv = LocalFormFactor.current == FormFactor.TV
    val metrics = if (tv) GuideMetrics.Tv else GuideMetrics.Wide
    val overlap = LocalTopChromeOverlap.current
    val perHour = with(LocalDensity.current) { metrics.perHour.toPx() }
    val scope = rememberCoroutineScope()
    val feed = model.feed
    val grid = remember(model, perHour) {
        GuideGridState(model.clock, scope, feed.origin, feed.horizon, perHour, rows = { model.rows }, favs = { model.favourites })
    }
    LaunchedEffect(grid) { snapshotFlow { feed.origin }.collect { grid.rebase(it, feed.horizon) } }
    LaunchedEffect(grid) { snapshotFlow { grid.clock.now }.collect { grid.followClock() } }
    LaunchedEffect(grid, feed.origin) {
        snapshotFlow { feed.pagesFor(grid.shownSince, grid.shownUntil + 1.hours) }.collectLatest { feed.ensure(it) }
    }
    LaunchedEffect(grid, entryChannel) {
        if (entryChannel != null && grid.selectedRow == null) grid.selectRow(entryChannel)
    }
    var pickingTime by remember { mutableStateOf(false) }
    if (pickingTime) {
        GuideTimePicker(
            at = grid.cursor.takeIf { it > grid.clock.now },
            accent = KobappTheme.colors.accLive,
            onPick = { grid.goTo(it); pickingTime = false },
            onDismiss = { pickingTime = false },
        )
    }
    BoxWithConstraints(modifier.fillMaxSize().growsUnderTopChrome()) {
        val room = maxHeight - overlap
        val stage = if (tv) (room * 0.46f).coerceIn(248.dp, 310.dp) else (room * 0.43f).coerceIn(272.dp, 380.dp)
        Column(Modifier.fillMaxSize()) {
            GuideStage(
                pick = {
                    if (grid.selectedRow == FavsRow) {
                        model.favourites.getOrNull(grid.favIndex)?.let(model::pickOf)
                    } else {
                        feed.rows.firstOrNull { it.channel.id == grid.selectedRow }?.let { GuidePick(it.channel, grid.cellOf(it)) }
                    }
                },
                model = model,
                metrics = metrics,
                roomy = tv || stage >= 300.dp,
                gutter = gutter,
                modifier = Modifier.height(stage + overlap),
                header = { Box(Modifier.padding(top = overlap)) { header() } },
                tools = { chips(grid::goTo) { pickingTime = true } },
            )
            GuideRuler(grid, metrics)
            GuideRows(model, grid, metrics, listState, entryChannel, notice, Modifier.weight(1f))
        }
    }
}

@Composable
private fun GuideRows(
    model: GuideModel,
    grid: GuideGridState,
    metrics: GuideMetrics,
    listState: LazyListState,
    entryChannel: String?,
    notice: (@Composable () -> Unit)?,
    modifier: Modifier,
) {
    val rows = model.rows
    if (rows.isEmpty()) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { GuideEmpty(model.feed) }
        return
    }
    val favs = model.favourites
    val focus = remember { GuideFocus() }
    val before = (if (notice != null) 1 else 0) + (if (favs.isNotEmpty()) 1 else 0)
    StayAtTop(listState, before)
    CenterFocusedRow(listState, focus, topRow = if (notice != null) 1 else 0)
    val channelPx = with(LocalDensity.current) { metrics.channelWidth.roundToPx() }
    val actions = remember(model, grid) {
        GuideRowActions(
            onPick = { row, cell ->
                grid.select(row.channel.id, cell)
                model.play(GuidePick(row.channel, cell))
            },
            onMore = { row, cell ->
                grid.select(row.channel.id, cell)
                model.panel = GuidePick(row.channel, cell)
            },
            onOpenChannel = { model.onOpenChannel(it.channel.id) },
        )
    }
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(top = 2.dp, bottom = KobappTheme.dimens.s6),
        verticalArrangement = Arrangement.spacedBy(GuideRowGap),
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds()
            .onSizeChanged { grid.viewWidth = it.width - channelPx }
            .shiftWheelScrolls(grid.scrollable)
            .scrollable(grid.scrollable, Orientation.Horizontal, reverseDirection = true)
            .focusReveal { key ->
                val at = if (key == FavsRow) before - 1 else before + rows.indexOfFirst { guideRowKey(it.channel.id) == key }
                (at >= 0 && (key == FavsRow || at >= before)).also { if (it) listState.scrollToItem(at) }
            },
    ) {
        if (notice != null) item(key = "notice") { Box(Modifier.padding(horizontal = 24.dp, vertical = 6.dp)) { notice() } }
        if (favs.isNotEmpty()) {
            item(key = FavsRow) {
                val decorated = focusDecorated()
                GuideFavsLane(
                    favs = favs,
                    clock = model.clock,
                    selected = grid.favIndex.coerceAtMost(favs.lastIndex),
                    ringed = !metrics.tv && grid.selectedRow == FavsRow && decorated,
                    cardWidth = metrics.favWidth,
                    height = metrics.rowHeight,
                    label = {
                        FavsLabel(
                            Modifier
                                .width(metrics.channelWidth)
                                .guidePointer(onHold = {}, onTap = { model.managingFollows = true })
                                .padding(start = 24.dp),
                        )
                    },
                    onStep = grid::stepFav,
                    onPick = { fav -> model.play(model.pickOf(fav)) },
                    onMore = { fav -> model.panel = model.pickOf(fav) },
                    onFocused = {
                        grid.selectRow(FavsRow)
                        focus.lazyIndex = before - 1
                    },
                    cardModifier = { index -> Modifier.onMouseRest(grid) { grid.selectFav(index) } },
                    modifier = Modifier.padding(bottom = 10.dp),
                )
            }
        }
        itemsIndexed(rows, key = { _, row -> row.channel.id }, contentType = { _, _ -> "channel" }) { index, row ->
            GuideGridRow(
                row = row,
                grid = grid,
                metrics = metrics,
                genre = model.genre,
                follows = model.follows,
                recordings = model.recordings,
                preferredEntry = row.channel.id == entryChannel,
                actions = actions,
                onFocused = { focus.lazyIndex = before + index },
            )
        }
    }
}

private fun Modifier.onMouseRest(grid: GuideGridState, onRest: () -> Unit): Modifier = pointerInput(grid) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            if (event.changes.first().type != PointerType.Mouse) continue
            if (event.type == PointerEventType.Enter) grid.hover(onRest) else if (event.type == PointerEventType.Exit) grid.endHover()
        }
    }
}

@Composable
internal fun GuideEmpty(feed: GuideFeed) {
    if (feed.loading) {
        CircularProgressIndicator(color = KobappTheme.colors.accLive, modifier = Modifier.size(28.dp))
    } else {
        EmptyState(icon = Icons.Outlined.Tv, title = "No guide data", subtitle = "Nothing is listed for these channels yet.")
    }
}

/** The clock along the top. Drawn, not composed, so a scroll costs one redraw. */
@Composable
private fun GuideRuler(grid: GuideGridState, metrics: GuideMetrics) {
    val colors = KobappTheme.colors
    val measurer = rememberTextMeasurer()
    val style = KobappTheme.type.caption.copy(color = colors.textLo)
    val nowStyle = KobappTheme.type.caption.copy(color = colors.bg, fontWeight = FontWeight.Bold)
    val labels = remember(measurer, style) { HashMap<Instant, TextLayoutResult>() }
    Spacer(
        Modifier.fillMaxWidth().height(RulerHeight).background(colors.bg).clipToBounds().drawWithCache {
            val channel = metrics.channelWidth.toPx()
            val fade = Brush.horizontalGradient(0f to colors.bg, 1f to Color.Transparent, startX = channel, endX = channel + 40.dp.toPx())
            val pad = 9.dp.toPx()
            onDrawBehind {
                val scale = grid.scale
                val now = grid.clock.now
                fun left(at: Instant) = channel + scale.x(at) - grid.x
                for (tick in ticksBetween(scale.time(grid.x) - 30.minutes, scale.time(grid.x + size.width), 30.minutes)) {
                    if ((tick - now).absoluteValue < 12.minutes) continue
                    val text = labels.getOrPut(tick) { measurer.measure(tick.localHhMm(), style) }
                    drawText(text, topLeft = Offset(left(tick) + 2.dp.toPx(), (size.height - text.size.height) / 2))
                }
                if (grid.x > 2f) drawRect(fade, Offset(channel, 0f), Size(40.dp.toPx(), size.height))
                drawRect(colors.bg, size = Size(channel, size.height))
                val text = measurer.measure(now.localHhMm(), nowStyle)
                val pill = Size(text.size.width + 2 * pad, text.size.height + 4.dp.toPx())
                val at = left(now)
                if (at > channel) {
                    val corner = Offset(at - pill.width / 2, (size.height - pill.height) / 2)
                    drawRoundRect(colors.accLive, corner, pill, CornerRadius(pill.height / 2))
                    drawText(text, topLeft = Offset(corner.x + pad, corner.y + 2.dp.toPx()))
                }
            }
        },
    )
}
