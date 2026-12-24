package dev.kobbler.app.data

import androidx.compose.runtime.Immutable
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The menu entries a group of Home rows belongs to; the group sits where the first shown one does. */
enum class HomeBlock(vararg val entries: String) {
    Watching("movies", "tv"),
    Sports("sports"),
    Live("livetv", "iptv"),
    Reading("audiobooks", "books"),
    ;

    fun placeIn(menu: List<MenuEntry>): Int =
        menu.indexOfFirst { !it.hidden && it.id in entries }.let { if (it < 0) menu.size else it }
}

@Immutable
data class HomeShelf(val key: String, val title: String, val block: HomeBlock, val items: List<RecentlyAddedItem>)

@Serializable
data class NextInSeriesDto(
    @SerialName("media_type") val mediaType: String,
    val id: String,
    val title: String,
    @SerialName("series_name") val seriesName: String,
    @SerialName("series_index") val seriesIndex: Double,
    @SerialName("cover_url") val coverUrl: String? = null,
)

internal fun DiscoverResponseDto.shelves(base: String): List<HomeShelf> = listOf(
    HomeShelf("sports", "Latest from your leagues", HomeBlock.Sports, recentSports.map { it.toShelfItem(base) }),
    HomeShelf("series", "Next in your series", HomeBlock.Reading, nextInSeries.map { it.toShelfItem(base) }),
    HomeShelf("audiobooks", "New audiobooks", HomeBlock.Reading, recentAudiobooks.orEmpty().map { it.toShelfItem("audiobook", base) }),
    HomeShelf("books", "New books", HomeBlock.Reading, recentEbooks.orEmpty().map { it.toShelfItem("book", base) }),
).filter { it.items.isNotEmpty() }

/** Books and sport have rows of their own, unless the server is too old to send them. */
internal fun DiscoverResponseDto.recentlyWatchable(): List<RecentItem> =
    if (recentEbooks == null) recentlyAdded else recentlyAdded.filter { it.itemType == "movie" || it.itemType == "episode" }

private fun bookLink(id: String) = "/library/books/$id"

private fun NextInSeriesDto.toShelfItem(base: String) = RecentlyAddedItem(
    itemType = mediaType,
    id = id,
    title = title,
    subtitle = "$seriesName, book ${seriesIndex.toString().removeSuffix(".0")}",
    imageUrl = resolveUrlOrNull(base, coverUrl).orEmpty(),
    link = bookLink(id),
)

private fun RecentBook.toShelfItem(itemType: String, base: String) = RecentlyAddedItem(
    itemType = itemType,
    id = id,
    title = title,
    subtitle = authors,
    imageUrl = resolveUrlOrNull(base, coverUrl).orEmpty(),
    link = bookLink(id),
)

private fun RecentTvEntry.toShelfItem(base: String) = RecentlyAddedItem(
    itemType = "event",
    id = episodeId,
    title = episodeTitle ?: showTitle,
    subtitle = showTitle,
    imageUrl = resolveUrlOrNull(base, showPosterUrl).orEmpty(),
    backdropUrl = resolveUrlOrNull(base, showBackdropUrl),
    link = "/sports/events/$episodeId",
    watched = watched,
)
