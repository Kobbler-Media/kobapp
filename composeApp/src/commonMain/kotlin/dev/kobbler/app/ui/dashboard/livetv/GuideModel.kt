package dev.kobbler.app.ui.dashboard.livetv

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.kobbler.app.data.LiveChannel
import dev.kobbler.app.data.LiveGuideEntry

/** A programme, or a channel with none, and where to watch it. */
@Immutable
internal data class GuidePick(val channel: LiveChannel, val cell: GuideCell?)

/** What the guide needs from the page around it, and what the page can be asked to do. */
@Stable
internal class GuideModel(
    val feed: GuideFeed,
    val clock: GuideClock,
    val follows: Follows,
    val recordings: GuideRecordings,
    private val favs: () -> List<GuideFav>,
    private val details: suspend (String) -> LiveGuideEntry,
    val onWatch: (LiveChannel) -> Unit,
    val onOpenChannel: (String) -> Unit,
    val onSeriesRule: ((String) -> Unit)?,
) {
    var genre by mutableStateOf<String?>(null)
    var station by mutableStateOf<String?>(null)
    /** What the programme panel is open on. */
    var panel by mutableStateOf<GuidePick?>(null)
    var managingFollows by mutableStateOf(false)

    val rows: List<GuideRow> by derivedStateOf { feed.rows.filter { it.channel.isIn(station) } }
    val genres: List<String> by derivedStateOf { guideGenres(feed.rows) }
    val favourites: List<GuideFav> by derivedStateOf { favs() }

    fun play(pick: GuidePick) {
        if (pick.cell == null || pick.cell.isOn(clock.now)) onWatch(pick.channel) else panel = pick
    }

    fun pickOf(fav: GuideFav): GuidePick {
        val channel = feed.rows.firstOrNull { it.channel.id == fav.channelId }?.channel ?: bareChannel(fav)
        return GuidePick(channel, singleCell(fav.show))
    }

    /** The guide's own entry for [show] when the listing it came from was a short one. */
    suspend fun fullShow(show: GuideShow): GuideShow {
        if (!show.recordable || show.synopsis != null) return show
        val listed = feed.rows.firstNotNullOfOrNull { row -> row.cells.firstNotNullOfOrNull { c -> c.shows.firstOrNull { it.id == show.id } } }
        return listed ?: runCatching { details(show.id).toShow() }.getOrNull() ?: show
    }
}

internal const val FavouriteStation = "favourite"

private fun LiveChannel.isIn(station: String?): Boolean = when (station) {
    null -> true
    FavouriteStation -> favourite
    else -> network == station
}

internal fun singleCell(show: GuideShow) = GuideCell(listOf(show), show.start, show.end)

private fun bareChannel(fav: GuideFav) = LiveChannel(
    id = fav.channelId, name = fav.channelName, lcn = null, callsign = null, logoUrl = fav.channelLogo, network = null,
    region = null, kind = null, hd = false, enabled = true, favourite = false, muxLabel = null, typeLabel = null,
    hasGuide = true, guideEntryCount = 0, videoCodec = null, audioCodec = null, signalQuality = null,
)

private val LeadingGenres = listOf("Movies", "Comedy", "Drama", "News", "Sports", "Sport", "Kids")
private const val MostGenres = 8

/** The genres worth a chip: the ones everybody looks for, then whatever else is on a lot. */
internal fun guideGenres(rows: List<GuideRow>): List<String> {
    val counts = HashMap<String, Int>()
    for (row in rows) for (cell in row.cells) for (show in cell.shows) for (genre in show.genres) counts[genre] = (counts[genre] ?: 0) + 1
    val leading = LeadingGenres.filter { it in counts }
    val rest = (counts.keys - leading.toSet()).sortedWith(compareByDescending<String> { counts.getValue(it) }.thenBy { it })
    return (leading + rest).take(MostGenres)
}
