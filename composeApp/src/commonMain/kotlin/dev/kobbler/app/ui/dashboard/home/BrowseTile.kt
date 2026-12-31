package dev.kobbler.app.ui.dashboard.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
import dev.kobbler.app.ui.components.FadeInImage
import dev.kobbler.app.ui.components.TvFocusScale
import dev.kobbler.app.ui.components.rememberTvFocusState
import dev.kobbler.app.ui.components.tvClickable
import dev.kobbler.app.ui.components.tvFocusGlow

internal enum class BrowseKind(val title: String) { Genre("Genres"), Network("Networks"), Studio("Studios") }

/** A genre, network or studio, and the list of what is in it. */
@Immutable
internal data class BrowseTile(val kind: BrowseKind, val name: String, val filter: TitleFilter, val art: String? = null)

internal fun genreTiles(choices: TitleChoices, kind: TitleKind = TitleKind.All): List<BrowseTile> = choices.genresFor(kind).map {
    BrowseTile(BrowseKind.Genre, it, TitleFilter(TitleList.Popular, kind = kind, genre = it), choices.genreArt[it])
}

/** Networks only have shows and studios only films, so each needs its section on. */
internal fun browseTiles(choices: TitleChoices, menu: List<MenuEntry>): List<BrowseTile> {
    val popular = TitleFilter(TitleList.Popular)
    val kind = when {
        !menu.shows("tv") -> TitleKind.Movies
        !menu.shows("movies") -> TitleKind.Shows
        else -> TitleKind.All
    }
    return genreTiles(choices, kind) +
        choices.networks.filter { menu.shows("tv") }.map { BrowseTile(BrowseKind.Network, it.name, popular.copy(kind = TitleKind.Shows, network = it.id)) } +
        choices.studios.filter { menu.shows("movies") }.map { BrowseTile(BrowseKind.Studio, it.name, popular.copy(kind = TitleKind.Movies, studio = it.id)) }
}

private const val MaxMatches = 4

internal fun List<BrowseTile>.matching(typed: String): List<BrowseTile> {
    val wanted = typed.trim()
    if (wanted.length < 3) return emptyList()
    return filter { " ${it.name}".contains(" $wanted", ignoreCase = true) }.take(MaxMatches)
}

@Composable
internal fun BrowseTileCard(tile: BrowseTile, onOpen: (TitleFilter) -> Unit, modifier: Modifier = Modifier) {
    val colors = KobappTheme.colors
    val focus = rememberTvFocusState()
    val genre = tile.kind == BrowseKind.Genre
    Box(
        modifier
            .size(width = if (genre) 168.dp else 148.dp, height = if (genre) 94.dp else 68.dp)
            .pointerHoverIcon(PointerIcon.Hand)
            .tvClickable(focus, null) { onOpen(tile.filter) }
            .tvFocusGlow(focus, 10f, TvFocusScale.Standard, colors.accHome)
            .clip(KobappTheme.shapes.card)
            .background(colors.elev2),
        contentAlignment = if (genre) Alignment.BottomStart else Alignment.Center,
    ) {
        if (tile.art != null) {
            FadeInImage(tile.art, contentDescription = null, modifier = Modifier.matchParentSize())
            Box(Modifier.matchParentSize().background(ArtScrim))
        }
        Text(
            tile.name,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            style = KobappTheme.type.body.copy(fontWeight = FontWeight.Bold),
            color = if (tile.art != null) Color.White else colors.textHi,
            textAlign = if (genre) TextAlign.Start else TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private val ArtScrim = Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.25f), Color.Black.copy(alpha = 0.8f)))
