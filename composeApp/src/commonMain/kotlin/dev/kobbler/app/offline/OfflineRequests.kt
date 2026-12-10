package dev.kobbler.app.offline

import dev.kobbler.app.data.Book
import dev.kobbler.app.data.Episode
import dev.kobbler.app.data.Movie
import dev.kobbler.app.data.Season
import dev.kobbler.app.data.TvShow
import dev.kobbler.app.data.localToday

fun OfflineEngine.downloadMovie(movie: Movie) =
    enqueue(if (movie.filePath != null) videoQuality(movieItem(movie)) else movieItem(movie).copy(streamed = true))

private fun movieItem(movie: Movie) = OfflineItem(
    kind = OfflineKind.Movie,
    mediaId = movie.id,
    title = movie.title,
    subtitle = movie.year.takeIf { it > 0 }?.toString(),
    posterUrl = movie.posterUrl,
    backdropUrl = movie.backdropUrl,
    durationSeconds = movie.runtimeMinutes?.times(60),
    files = listOf(OfflineFile(MediaFilePath)),
    kidsAllowed = movie.kidsAllowed,
)

/** Anything short of the original can only come from a copy the server makes. */
private fun videoQuality(item: OfflineItem): OfflineItem {
    val quality = DownloadQuality.current
    return item.copy(quality = quality.wire, exportQuality = quality.wire.takeIf { quality != DownloadQuality.Original })
}

/**
 * An episode the server only streams is saved from its stream when [fromStream] allows it:
 * that is the stream's own file, with no copy to make at a lower quality.
 */
fun OfflineEngine.downloadEpisodes(show: TvShow, episodes: List<Episode>, fromStream: Boolean = false) {
    for (season in show.seasons) {
        for (episode in season.episodes) {
            if (!episode.savableOffline(fromStream) || episodes.none { it.id == episode.id }) continue
            val item = episodeItem(show, season, episode) ?: continue
            enqueue(if (episode.filePath != null) videoQuality(item) else item.copy(streamed = true))
        }
    }
}

fun Episode.savableOffline(canStream: Boolean): Boolean =
    filePath != null || (canStream && airDate?.let { it > localToday() } != true)

private fun episodeItem(show: TvShow, season: Season, episode: Episode): OfflineItem? =
    OfflineItem(
        kind = OfflineKind.Episode,
        mediaId = episode.id ?: return null,
        title = episode.title,
        showId = show.id,
        showTitle = show.title,
        showPosterUrl = show.posterUrl,
        seasonNumber = season.number,
        episodeNumber = episode.number,
        posterUrl = episode.thumbnailUrl ?: show.backdropUrl ?: show.posterUrl,
        backdropUrl = show.backdropUrl,
        durationSeconds = episode.runtimeMinutes?.times(60),
        files = listOf(OfflineFile(MediaFilePath)),
        kidsAllowed = show.kidsAllowed,
    )

/** Every episode there is, and every one that arrives after. */
fun OfflineEngine.downloadShow(show: TvShow, fromStream: Boolean = false) {
    downloadEpisodes(show, show.seasons.flatMap { it.episodes }, fromStream)
    setAutoDownload(show, true, fromStream)
}

fun OfflineEngine.setAutoDownload(show: TvShow, on: Boolean, fromStream: Boolean = false) {
    if (!on) return unsubscribe(show.id)
    val subscription = ShowSubscription(show.id, show.title, show.posterUrl, fromStream = fromStream)
    subscribe(subscription.copy(knownEpisodeIds = newEpisodes(show, subscription).mapNotNull { it.id }.toSet()))
}

/** The format the reader opens, or null when there is nothing on the book it can read. */
fun offlineBookFormat(book: Book): String? {
    val formats = book.formats.map { it.uppercase() }
    return ReadableOfflineFormats.firstOrNull { it in formats }
}

private val ReadableOfflineFormats = listOf("EPUB", "KEPUB", "CBZ")

fun OfflineEngine.downloadBook(book: Book) {
    val format = offlineBookFormat(book) ?: return
    enqueue(
        OfflineItem(
            kind = OfflineKind.Book,
            mediaId = book.id,
            title = book.title,
            subtitle = book.author,
            posterUrl = book.coverUrl,
            bookFormat = format,
            // Ebooks are read from their reader pack, captured whole while preparing; only
            // comics are still opened from the archive itself.
            files = if (format.lowercase() in ComicFormats) listOf(OfflineFile("book.${format.lowercase()}")) else emptyList(),
        ),
    )
}

fun OfflineEngine.downloadAudiobook(book: Book) = enqueue(
    OfflineItem(
        kind = OfflineKind.Audiobook,
        mediaId = book.id,
        title = book.title,
        subtitle = book.narrator ?: book.author,
        posterUrl = book.coverUrl,
        durationSeconds = book.durationSeconds?.toInt(),
    ),
)
