package dev.kobbler.app.ui.dashboard.livetv

import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal const val FavsRow = "favs"

// Hours of the guide shown left of now, and left of a programme stepped to.
private const val BeforeNow = 0.3f
private const val BeforeStep = 0.15f
// Long enough that crossing cells on the way to a button does not change what it is about.
private const val HoverDwellMs = 200L
private val OffScreen = 15.minutes

/**
 * Where the time-aligned guide is scrolled to and which programme it is about. [x] is read
 * while placing and drawing only, so a scroll moves cells without recomposing them.
 */
@Stable
internal class GuideGridState(
    val clock: GuideClock,
    private val scope: CoroutineScope,
    origin: Instant,
    horizon: Instant,
    perHour: Float,
    private val rows: () -> List<GuideRow>,
    private val favs: () -> List<GuideFav>,
) {
    private val track = GuideScroll(scope, origin, horizon, perHour) { it - viewWidth }
    var viewWidth by mutableIntStateOf(0)
    val scale: GuideScale get() = track.scale
    val x: Float get() = track.x
    val scrollable get() = track.scrollable
    var selectedRow by mutableStateOf<String?>(null)
        private set
    private var time by mutableStateOf<Instant?>(null)
    var favIndex by mutableIntStateOf(0)
        private set
    /** Where a programme already on begins to show, so its title is cut to what is on screen. */
    var shownFrom by mutableStateOf(origin)
        private set

    private var restX = 0f
    private var hovering: Job? = null

    val cursor: Instant get() = liveCursor(time, clock.now) ?: clock.now

    init {
        followClock()
    }

    /** Keeps now where it was on screen, unless the viewer has scrolled off to another time. */
    fun followClock() {
        val following = abs(x - restX) < 2f && !track.isAnimating
        restX = (scale.x(clock.now) - BeforeNow * scale.perHour).coerceAtLeast(0f)
        if (following) track.jumpTo(restX)
        val from = scale.time(restX)
        if ((from - shownFrom).absoluteValue >= 10.minutes) shownFrom = from
    }

    fun rebase(origin: Instant, horizon: Instant) {
        val rest = scale.time(restX)
        track.rebase(origin, horizon)
        restX = scale.x(rest)
        followClock()
    }

    fun visible(cells: List<GuideCell>): IntRange {
        val margin = OffScreen
        return cellsBetween(cells, scale.time(x) - margin, scale.time(x + viewWidth) + margin)
    }

    val shownUntil: Instant by derivedStateOf {
        // In whole hours, so a scroll does not ask for the same page on every frame.
        val hours = ((x + viewWidth) / scale.perHour).toInt() + 1
        scale.time(hours * scale.perHour)
    }
    val shownSince: Instant by derivedStateOf { scale.time((x / scale.perHour).toInt() * scale.perHour) }

    fun cellOf(row: GuideRow): GuideCell? = row.cells.getOrNull(cellIndexAt(row.cells, cursor))

    fun selectedCell(row: GuideRow): GuideCell? = if (selectedRow == row.channel.id) cellOf(row) else null

    fun selectRow(id: String) {
        hovering?.cancel()
        selectedRow = id
        val cell = rows().firstOrNull { it.channel.id == id }?.let(::selectedCell) ?: return
        val left = scale.x(cell.start)
        if (left > x + viewWidth - scale.perHour * BeforeNow || scale.x(cell.end) < x) scrollToCell(cell)
    }

    fun step(row: GuideRow, forward: Boolean): Boolean {
        val next = stepCursor(row.cells, time, clock.now, forward) ?: return forward
        time = next.time
        selectedCell(row)?.let(::scrollToCell)
        return true
    }

    fun stepFav(forward: Boolean): Boolean {
        val next = favIndex + if (forward) 1 else -1
        if (next !in favs().indices) return forward
        favIndex = next
        return true
    }

    fun select(row: String, cell: GuideCell?) {
        selectedRow = row
        time = cell?.let { liveCursor(it.start, clock.now) }
    }

    fun selectFav(index: Int) {
        selectedRow = FavsRow
        favIndex = index
    }

    fun hover(pick: () -> Unit) {
        hovering?.cancel()
        hovering = scope.launch {
            delay(HoverDwellMs)
            pick()
        }
    }

    fun endHover() {
        hovering?.cancel()
    }

    /** Null goes back to now. */
    fun goTo(at: Instant?) {
        time = liveCursor(at, clock.now)
        track.animateTo(if (time == null) restX else scale.x(time!!) - BeforeStep * scale.perHour)
    }

    private fun scrollToCell(cell: GuideCell) =
        track.animateTo(if (cell.isOn(clock.now)) restX else scale.x(cell.start) - BeforeStep * scale.perHour)
}
