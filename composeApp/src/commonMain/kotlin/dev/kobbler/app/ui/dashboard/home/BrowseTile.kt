package dev.kobbler.app.ui.dashboard.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.MenuEntry
import dev.kobbler.app.data.TitleChoices
import dev.kobbler.app.data.TitleFilter
import dev.kobbler.app.data.TitleKind
import dev.kobbler.app.data.TitleList
import dev.kobbler.app.data.shows
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.TvFocusScale
import dev.kobbler.app.ui.components.rememberTvFocusState
import dev.kobbler.app.ui.components.tvClickable
import dev.kobbler.app.ui.components.tvFocusGlow

internal enum class BrowseKind(val title: String) { Genre("Genres"), Network("Networks"), Studio("Studios") }

/** A genre, network or studio, and the list of what is in it. */
@Immutable
internal data class BrowseTile(val kind: BrowseKind, val name: String, val filter: TitleFilter)

/** Networks only have shows and studios only films, so each needs its section on. */
internal fun browseTiles(choices: TitleChoices, menu: List<MenuEntry>): List<BrowseTile> {
    val popular = TitleFilter(TitleList.Popular)
    return choices.genres.map { BrowseTile(BrowseKind.Genre, it, popular.copy(genre = it)) } +
        choices.networks.filter { menu.shows("tv") }.map { BrowseTile(BrowseKind.Network, it.name, popular.copy(kind = TitleKind.Shows, network = it.id)) } +
        choices.studios.filter { menu.shows("movies") }.map { BrowseTile(BrowseKind.Studio, it.name, popular.copy(kind = TitleKind.Movies, studio = it.id)) }
}

private const val MaxMatches = 4

internal fun List<BrowseTile>.matching(typed: String): List<BrowseTile> {
    val wanted = typed.trim()
    if (wanted.length < 3) return emptyList()
    return filter { " ${it.name}".contains(" $wanted", ignoreCase = true) }.take(MaxMatches)
}

private val GenreColors = mapOf(
    "Action" to Color.hsl(12f, 0.60f, 0.36f),
    "Animation" to Color.hsl(172f, 0.45f, 0.30f),
    "Comedy" to Color.hsl(38f, 0.65f, 0.34f),
    "Crime" to Color.hsl(215f, 0.30f, 0.30f),
    "Documentary" to Color.hsl(95f, 0.28f, 0.28f),
    "Drama" to Color.hsl(345f, 0.40f, 0.36f),
    "Family" to Color.hsl(205f, 0.50f, 0.38f),
    "Fantasy" to Color.hsl(280f, 0.38f, 0.38f),
    "History" to Color.hsl(28f, 0.38f, 0.28f),
    "Horror" to Color.hsl(0f, 0.55f, 0.22f),
    "Music" to Color.hsl(312f, 0.42f, 0.36f),
    "Mystery" to Color.hsl(240f, 0.30f, 0.32f),
    "Reality" to Color.hsl(188f, 0.45f, 0.30f),
    "Romance" to Color.hsl(335f, 0.45f, 0.42f),
    "Science Fiction" to Color.hsl(198f, 0.55f, 0.30f),
    "Thriller" to Color.hsl(260f, 0.30f, 0.32f),
    "War" to Color.hsl(75f, 0.22f, 0.25f),
    "Western" to Color.hsl(22f, 0.50f, 0.32f),
)

@Composable
internal fun BrowseTileCard(tile: BrowseTile, onOpen: (TitleFilter) -> Unit, modifier: Modifier = Modifier) {
    val colors = KobappTheme.colors
    val focus = rememberTvFocusState()
    val color = GenreColors[tile.name].takeIf { tile.kind == BrowseKind.Genre }
    Box(
        modifier
            .size(width = if (color != null) 164.dp else 148.dp, height = if (color != null) 84.dp else 68.dp)
            .pointerHoverIcon(PointerIcon.Hand)
            .tvClickable(focus, null) { onOpen(tile.filter) }
            .tvFocusGlow(focus, 10f, TvFocusScale.Standard, colors.accHome)
            .clip(KobappTheme.shapes.card)
            .background(color ?: colors.elev2),
        contentAlignment = if (color != null) Alignment.TopStart else Alignment.Center,
    ) {
        if (color != null) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 8.dp, y = 24.dp)
                    .rotate(16f)
                    .size(width = 52.dp, height = 78.dp)
                    .background(Color.White.copy(alpha = 0.15f), RoundedCornerShape(5.dp)),
            )
        }
        Text(
            tile.name,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            style = KobappTheme.type.body.copy(fontWeight = FontWeight.Bold),
            color = if (color != null) Color.White else colors.textHi,
            textAlign = if (color != null) TextAlign.Start else TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
