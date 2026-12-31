package dev.kobbler.app.ui.dashboard.livetv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.LiveFacets
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.KobChip
import dev.kobbler.app.ui.components.KobChipStyle
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.focusKeyGroup
import kotlin.time.Instant
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

private const val TonightHour = 19
private const val LateHour = 23
private const val MorningHour = 7

/** The times worth one press; null is now. */
internal fun guideJumps(now: Instant, tz: TimeZone = TimeZone.currentSystemDefault()): List<Pair<String, Instant?>> {
    val local = now.toLocalDateTime(tz)
    fun at(hour: Int, minute: Int = 0) = local.date.atTime(LocalTime(hour, minute)).toInstant(tz)
    val morning = at(MorningHour).takeIf { it > now } ?: local.date.plus(DatePeriod(days = 1)).atTime(LocalTime(MorningHour, 0)).toInstant(tz)
    return listOfNotNull(
        "Now" to null,
        ("Tonight" to at(TonightHour, 30)).takeIf { local.hour in MorningHour until TonightHour - 1 },
        ("Late" to at(LateHour)).takeIf { local.hour in MorningHour until LateHour - 1 },
        "Morning" to morning,
    )
}

/** Times to jump to, genres that dim the rest, and the channels to list. Never where the page's focus starts. */
@Composable
internal fun GuideChips(
    model: GuideModel,
    facets: LiveFacets,
    accent: Color,
    contentPadding: PaddingValues,
    onJump: ((Instant?) -> Unit)?,
    onPickTime: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val jumps = remember { guideJumps(nowInstant()) }
    LazyRow(
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.focusKeyGroup("guidechips"),
    ) {
        if (onJump != null) {
            items(jumps, key = { "jump.${it.first}" }) { (label, at) -> Chip("jump.$label", label, false, accent) { onJump(at) } }
            item(key = "time") { GuideTimeChip(accent, onPickTime) }
            item(key = "rule.time") { ChipRule() }
        }
        item(key = "genre.all") { Chip("genre.all", "Everything", model.genre == null, accent) { model.genre = null } }
        items(model.genres, key = { "genre.$it" }) { genre ->
            Chip("genre.$genre", genre, model.genre == genre, accent) { model.genre = genre.takeIf { it != model.genre } }
        }
        item(key = "rule.genre") { ChipRule() }
        val favourites = facets.status.firstOrNull { it.value == FavouriteStation }?.count ?: 0
        if (favourites > 0) {
            item(key = "station.favourite") {
                Chip("station.favourite", "Favourite channels $favourites", model.station == FavouriteStation, accent) {
                    model.station = FavouriteStation.takeIf { it != model.station }
                }
            }
        }
        items(facets.network, key = { "station.${it.value}" }) { network ->
            Chip("station.${network.value}", network.label, model.station == network.value, accent) {
                model.station = network.value.takeIf { it != model.station }
            }
        }
        item(key = "following") { Chip("following", "Following", false, accent) { model.managingFollows = true } }
    }
}

@Composable
private fun Chip(focusKey: String, text: String, selected: Boolean, accent: Color, onClick: () -> Unit) {
    KobChip(
        text = text,
        style = if (selected) KobChipStyle.FilterChosen else KobChipStyle.Filter,
        accent = accent,
        onClick = onClick,
        modifier = Modifier.focusKey(focusKey, entryEligible = false),
    )
}

@Composable
private fun ChipRule() {
    Box(Modifier.padding(horizontal = 6.dp).size(width = 1.dp, height = 18.dp).background(KobappTheme.colors.line))
}
