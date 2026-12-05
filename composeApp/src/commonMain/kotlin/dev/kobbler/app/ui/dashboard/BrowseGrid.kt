package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.ui.unit.Dp

// Wide screens keep every cell at the rails' exact poster width, the slack going under the
// alphabet bar. A phone has no bar to hide it, so its columns share the row out instead,
// with Home's poster as the floor.
internal fun browseGridCells(poster: Dp, phone: Boolean): GridCells =
    if (phone) GridCells.Adaptive(poster) else GridCells.FixedSize(poster)

/**
 * What a browse grid leaves unused at its end, in pixels as the grid itself measures. A
 * `GridCells.FixedSize` grid lays out whole columns from the start, and a full-span item is
 * only as wide as those columns, so a rail bleeding to the screen edge has to cover this as
 * well as the content padding.
 */
internal fun browseGridSlackPx(phone: Boolean, viewport: Int, start: Int, end: Int, cell: Int, gap: Int): Int {
    if (phone) return 0
    val available = viewport - start - end
    if (available < cell) return 0
    val columns = (available + gap) / (cell + gap)
    return available - (cell * columns + gap * (columns - 1))
}
