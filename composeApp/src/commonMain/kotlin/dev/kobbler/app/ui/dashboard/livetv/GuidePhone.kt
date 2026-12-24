package dev.kobbler.app.ui.dashboard.livetv

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.LocalTopChromeOverlap
import dev.kobbler.app.ui.PinnedHeader
import dev.kobbler.app.ui.components.KobChip
import dev.kobbler.app.ui.dashboard.home.shiftWheelScrolls
import dev.kobbler.app.ui.scrollsUnderTopChrome
import dev.kobbler.kobfocus.focusKey
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.flow.collectLatest

private val OneLineHeader = 600.dp
private val LaneHeight = 78.dp
private val LabelWidth = 68.dp
private val RulerPerHour = 110.dp

/** A phone has no room for a grid: one ruler moves every channel, and each also swipes alone. */
@Composable
internal fun GuidePhone(
    model: GuideModel,
    listState: LazyListState,
    entryChannel: String?,
    gutter: Dp,
    notice: (@Composable () -> Unit)?,
    header: @Composable () -> Unit,
    chips: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val feed = model.feed
    val clock = model.clock
    val scope = rememberCoroutineScope()
    val perHour = with(LocalDensity.current) { RulerPerHour.toPx() }
    val ruler = remember(model, perHour) {
        GuideScroll(scope, feed.origin, feed.horizon, perHour) { it }.apply { jumpTo(scale.x(clock.now)) }
    }
    val at by remember(ruler) { derivedStateOf { rulerTime(ruler.scale.time(ruler.x), clock.now) } }
    LaunchedEffect(ruler) { snapshotFlow { feed.origin }.collect { ruler.rebase(it, feed.horizon) } }
    LaunchedEffect(ruler) {
        // Judged against the last tick: a phone woken after hours is still where now was.
        var last = clock.now
        snapshotFlow { clock.now }.collect { now ->
            val following = rulerTime(ruler.scale.time(ruler.x), last) == null
            if (following && !ruler.scrollable.isScrollInProgress) ruler.jumpTo(ruler.scale.x(now))
            last = now
        }
    }
    LaunchedEffect(ruler, feed.origin) {
        snapshotFlow { (at ?: clock.now).let { feed.pagesFor(it, it + 3.hours) } }.collectLatest { feed.ensure(it) }
    }
    val goTo = { to: Instant? -> ruler.animateTo(ruler.scale.x(to ?: clock.now)) }
    var pickingTime by remember { mutableStateOf(false) }
    if (pickingTime) {
        GuideTimePicker(
            at = at,
            accent = KobappTheme.colors.accLive,
            onPick = { goTo(it); pickingTime = false },
            onDismiss = { pickingTime = false },
        )
    }
    PinnedHeader(
        header = {
            Column {
                header()
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val title = @Composable { RulerTitle({ at }, clock, gutter, onNow = { goTo(null) }, onPickTime = { pickingTime = true }) }
                    if (maxWidth >= OneLineHeader) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) { title() }
                            Box(Modifier.weight(1f)) { TimeRuler(ruler, clock) }
                        }
                    } else {
                        Column {
                            title()
                            TimeRuler(ruler, clock)
                        }
                    }
                }
            }
        },
        modifier = modifier.fillMaxSize(),
        solid = true,
    ) {
        val rows = model.rows
        if (rows.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { GuideEmpty(feed) }
            return@PinnedHeader
        }
        val favs = model.favourites
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = 4.dp + LocalTopChromeOverlap.current, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.scrollsUnderTopChrome(listState).fillMaxSize(),
        ) {
            item(key = "chips") { chips() }
            if (notice != null) item(key = "notice") { Box(Modifier.padding(horizontal = gutter)) { notice() } }
            if (favs.isNotEmpty()) {
                item(key = FavsRow) { PhoneFavs(favs, model) }
            }
            items(rows, key = { it.channel.id }, contentType = { "channel" }) { row ->
                ChannelLane(
                    focusKey = guideRowKey(row.channel.id),
                    name = row.channel.name,
                    cells = row.cells,
                    clock = clock,
                    at = { at },
                    height = LaneHeight,
                    follows = model.follows,
                    genre = model.genre,
                    isRecording = { cell -> cell.shows.any(model.recordings::isSet) },
                    preferredEntry = row.channel.id == entryChannel,
                    label = {
                        ChannelLabel(
                            row.channel.name,
                            row.channel.logoUrl,
                            Modifier
                                .width(LabelWidth)
                                .fillMaxHeight()
                                .guidePointer(onHold = {}, onTap = { model.onOpenChannel(row.channel.id) })
                                .padding(start = 14.dp, end = 10.dp),
                        )
                    },
                    onPick = { cell -> if (cell == null) model.onWatch(row.channel) else model.panel = GuidePick(row.channel, cell) },
                    onMore = { cell -> model.panel = GuidePick(row.channel, cell) },
                )
            }
        }
    }
}

@Composable
private fun PhoneFavs(favs: List<GuideFav>, model: GuideModel) {
    var selected by remember { mutableIntStateOf(0) }
    val open = { fav: GuideFav -> model.panel = model.pickOf(fav) }
    GuideFavsLane(
        favs = favs,
        clock = model.clock,
        selected = selected.coerceAtMost(favs.lastIndex),
        ringed = false,
        cardWidth = 246.dp,
        height = LaneHeight,
        label = {
            Box(
                Modifier.width(LabelWidth).fillMaxHeight().guidePointer(onHold = {}, onTap = { model.managingFollows = true }),
                contentAlignment = Alignment.Center,
            ) { FavsLabel(text = null) }
        },
        onStep = { forward ->
            val next = selected + if (forward) 1 else -1
            if (next in favs.indices) selected = next
            next in favs.indices || forward
        },
        onPick = open,
        onMore = open,
        modifier = Modifier.padding(bottom = 10.dp),
    )
}

@Composable
private fun RulerTitle(at: () -> Instant?, clock: GuideClock, gutter: Dp, onNow: () -> Unit, onPickTime: () -> Unit) {
    val colors = KobappTheme.colors
    // Five minutes at a time: the ruler moves a pixel at a time and the title need not.
    val shown by remember(clock) {
        derivedStateOf { at()?.let { Instant.fromEpochSeconds(it.epochSeconds / 300 * 300) } }
    }
    val part by remember(clock) { derivedStateOf { dayPart(shown ?: clock.now, clock.now) } }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().height(52.dp).padding(horizontal = gutter),
    ) {
        Text(shown?.localHhMm() ?: "On now", style = KobappTheme.type.h2.copy(fontWeight = FontWeight.Bold, fontSize = 28.sp), color = colors.textHi, maxLines = 1)
        Text(part, style = KobappTheme.type.bodySm, color = colors.textLo, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (shown != null) KobChip("Back to now", onClick = onNow, modifier = Modifier.focusKey("backtonow", entryEligible = false))
        PanelIcon(Icons.Outlined.CalendarMonth, "Pick a time", colors.textMd, "guidetime", onPickTime)
    }
}

/** The time under the middle mark is the one every channel shows. */
@Composable
private fun TimeRuler(ruler: GuideScroll, clock: GuideClock) {
    val colors = KobappTheme.colors
    val measurer = rememberTextMeasurer()
    val style = KobappTheme.type.caption.copy(color = colors.textMd)
    val labels = remember(measurer, style) { HashMap<Instant, TextLayoutResult>() }
    Spacer(
        Modifier
            .fillMaxWidth()
            .height(54.dp)
            .clipToBounds()
            .semantics { contentDescription = "Time ruler" }
            .scrollable(ruler.scrollable, Orientation.Horizontal, reverseDirection = true)
            .shiftWheelScrolls(ruler.scrollable)
            .drawBehind {
                val middle = size.width / 2
                val scale = ruler.scale
                fun left(at: Instant) = middle + scale.x(at) - ruler.x
                val from = scale.time((ruler.x - middle - 40.dp.toPx()).coerceAtLeast(0f))
                for (tick in ticksBetween(from, scale.time(ruler.x + middle + 40.dp.toPx()), 15.minutes)) {
                    val onHour = tick.isLocalHour()
                    val x = left(tick)
                    val top = size.height - (if (onHour) 24.dp else 18.dp).toPx()
                    drawLine(if (onHour) colors.textLo else colors.line, Offset(x, top), Offset(x, size.height - 10.dp.toPx()), 1.dp.toPx())
                    if (!onHour) continue
                    val text = labels.getOrPut(tick) { measurer.measure(tick.localHhMm(), style) }
                    drawText(text, topLeft = Offset(x - text.size.width / 2, 6.dp.toPx()))
                }
                val mark = 3.dp.toPx()
                drawRoundRect(colors.accLive, Offset(middle - mark / 2, size.height - 30.dp.toPx()), Size(mark, 24.dp.toPx()), CornerRadius(mark / 2))
                val now = left(clock.now)
                if (now in 0f..size.width) drawCircle(colors.accLive, 2.5.dp.toPx(), Offset(now, size.height - 4.dp.toPx()))
            },
    )
}
