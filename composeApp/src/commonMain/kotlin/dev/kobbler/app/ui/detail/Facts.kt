package dev.kobbler.app.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.Movie
import dev.kobbler.app.data.TvShow
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.detail.tvshow.fullDate

private val FactWidth = 230.dp

internal typealias Fact = Pair<String, String>

private fun fact(label: String, value: String?): Fact? = value?.takeIf { it.isNotBlank() }?.let { label to it }

private fun people(one: String, names: List<String>): Fact? =
    fact(if (names.size > 1) "${one}s" else one, names.joinToString(", "))

internal fun movieFacts(movie: Movie, released: Boolean = true, onDisk: String? = null, season: String? = null): List<Fact> = listOfNotNull(
    fact("Season", season),
    people("Director", movie.directors),
    people("Writer", movie.writers),
    fact("Released", movie.releaseDate?.let(::fullDate)?.takeIf { released }),
    fact("Original title", movie.originalTitle),
    fact("In your library", onDisk),
)

internal fun showFacts(show: TvShow): List<Fact> = listOfNotNull(
    fact("Created by", show.creators.joinToString(", ")),
    fact("First aired", show.firstAired?.let(::fullDate)),
    fact("Status", show.status),
    fact("Next episode", show.nextAiring),
    fact("Episodes", episodeCount(show)),
    fact("Original title", show.originalTitle),
)

private fun episodeCount(show: TvShow): String? {
    val episodes = show.regularEpisodes
    // A show the library lacks lists only the seasons looked at so far, under no ids.
    if (episodes.isEmpty() || episodes.any { it.id == null }) return null
    val have = episodes.count { it.filePath != null }
    val seasons = show.regularSeasons.size
    return listOfNotNull(
        "${episodes.size} in $seasons season${if (seasons == 1) "" else "s"}",
        "$have in your library".takeIf { have in 1 until episodes.size },
    ).joinToString(" · ")
}

@Composable
internal fun FactLines(facts: List<Fact>, formFactor: FormFactor) {
    if (formFactor == FormFactor.Phone) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            facts.forEach { (label, value) -> InfoLine(label, value, formFactor) }
        }
        return
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(32.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        facts.forEach { (label, value) ->
            Column(Modifier.width(FactWidth), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(label, style = KobappTheme.type.bodySm, color = KobappTheme.colors.textLo)
                Text(value, style = KobappTheme.type.body, color = KobappTheme.colors.textHi)
            }
        }
    }
}
