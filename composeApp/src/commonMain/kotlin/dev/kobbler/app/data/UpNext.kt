package dev.kobbler.app.data

import androidx.compose.runtime.Immutable

enum class UpNextReason {
    Resume, NewEpisode, NewSeason, NextInSeries, Schedule, Live, Companion, Recommended, FollowUp,
}

@Immutable
data class UpNextItem(
    val started: Boolean,
    val inLibrary: Boolean,
    val title: String,
    val subtitle: String?,
    val mediaType: MediaType,
    val mediaId: String,
    val progress: Float? = null,
    val mediaArtUrl: String? = null,
    val backdropUrl: String? = null,
    val logoUrl: String? = null,
    val link: String? = null,
    val tail: String? = null,
    val remainingSeconds: Int? = null,
    val source: ContinueItem? = null,
)

fun ContinueItem.toUpNextItem() = UpNextItem(
    started = started,
    inLibrary = inLibrary,
    title = title,
    subtitle = subtitle,
    mediaType = mediaType,
    mediaId = id,
    progress = progress.takeIf { it > 0f && it < 1f },
    mediaArtUrl = imageUrl,
    backdropUrl = backdropUrl,
    logoUrl = logoUrl,
    link = link,
    remainingSeconds = remainingSeconds,
    source = this,
)
