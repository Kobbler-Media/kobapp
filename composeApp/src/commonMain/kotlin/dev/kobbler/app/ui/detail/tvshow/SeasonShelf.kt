package dev.kobbler.app.ui.detail.tvshow

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.Season
import dev.kobbler.app.theme.KobappTheme
import kotlinx.datetime.LocalDate

/** How many of a season's episodes are in the library, of those there could be by now. */
internal data class SeasonShelf(val have: Int, val aired: Int)

internal fun Season.shelf(today: LocalDate) = SeasonShelf(
    have = episodes.count { it.filePath != null },
    aired = episodes.count { ep -> ep.filePath != null || ep.airDate.let { it == null || it <= today } },
)

@Composable
internal fun ShelfMark(shelf: SeasonShelf, modifier: Modifier = Modifier, tint: Color = KobappTheme.colors.ok) {
    val colors = KobappTheme.colors
    if (shelf.have == shelf.aired) {
        Icon(Icons.Outlined.Check, contentDescription = "All in your library", tint = tint, modifier = modifier.size(14.dp))
        return
    }
    val label = if (shelf.have == 0) "None in your library" else "${shelf.have} of ${shelf.aired} in your library"
    Canvas(modifier.size(12.dp).semantics { contentDescription = label }) {
        val stroke = Stroke(2.dp.toPx())
        val inset = stroke.width / 2
        val arc = Size(size.width - stroke.width, size.height - stroke.width)
        drawArc(colors.textXlo, 0f, 360f, useCenter = false, topLeft = Offset(inset, inset), size = arc, style = stroke)
        drawArc(tint, -90f, 360f * shelf.have / shelf.aired, useCenter = false, topLeft = Offset(inset, inset), size = arc, style = stroke)
    }
}
