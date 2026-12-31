package dev.kobbler.app.ui.components

import dev.kobbler.app.data.Book
import dev.kobbler.app.data.ContinueItem
import dev.kobbler.app.data.DiscoverItem
import dev.kobbler.app.data.Movie
import dev.kobbler.app.data.RecentlyAddedItem
import dev.kobbler.app.data.TvShow
import dev.kobbler.app.data.UpNextItem
import dev.kobbler.app.data.UpcomingItem

fun UpNextItem.spotlight() = Spotlight(backdropUrl = backdropUrl, posterUrl = mediaArtUrl, title = title, eyebrow = "Up next", logoUrl = logoUrl, facts = subtitle)

fun UpcomingItem.spotlight() = Spotlight(backdropUrl = backdropUrl, posterUrl = imageUrl, title = title, facts = subtitle)

fun ContinueItem.spotlight() = Spotlight(backdropUrl = backdropUrl, posterUrl = imageUrl, title = title)

fun RecentlyAddedItem.spotlight() = Spotlight(backdropUrl = backdropUrl, posterUrl = imageUrl, title = title, facts = subtitle)

fun DiscoverItem.spotlight() = Spotlight(
    backdropUrl = backdropUrl,
    posterUrl = posterUrl,
    title = title,
    facts = listOfNotNull(year?.toString(), "TV series".takeIf { mediaType == "tv" }, genres.take(3).joinToString(", ").ifEmpty { null }).joinToString(" · "),
    overview = description,
)

fun Movie.spotlight() = Spotlight(backdropUrl = backdropUrl, posterUrl = posterUrl, title = title)

fun TvShow.spotlight() = Spotlight(backdropUrl = backdropUrl, posterUrl = posterUrl, title = title)

fun Book.spotlight() = Spotlight(posterUrl = coverUrl, title = title)
