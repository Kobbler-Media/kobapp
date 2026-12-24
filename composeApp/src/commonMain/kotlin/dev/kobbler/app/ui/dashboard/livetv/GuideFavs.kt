package dev.kobbler.app.ui.dashboard.livetv

import androidx.compose.runtime.Immutable
import dev.kobbler.app.data.LiveFollowAiring
import dev.kobbler.app.data.LiveOnNow
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

private const val FavsFilled = 4

/** A card in the Favs row: a followed show's next airing, or a guess from what is usually watched. */
@Immutable
internal data class GuideFav(
    val show: GuideShow,
    val channelId: String,
    val channelName: String,
    val channelLogo: String?,
    val followed: Boolean,
) {
    val key get() = "$channelId.${show.id}"
}

/** Followed shows, on now and then soonest. The learned ones only fill a short row out. */
internal fun pickFavs(followed: List<GuideFav>, learned: List<GuideFav>, now: Instant): List<GuideFav> {
    val mine = followed.filter { it.show.end > now }
        .distinctBy { it.key }
        .sortedWith(compareBy<GuideFav> { !it.show.isOn(now) }.thenBy { it.show.start })
    val taken = mine.mapTo(mutableSetOf()) { it.show.matchTitle.key }
    val guesses = learned.filter { it.show.end > now && taken.add(it.show.matchTitle.key) }
    return mine + guesses.take((FavsFilled - mine.size).coerceAtLeast(0))
}

internal fun LiveFollowAiring.toFav(): GuideFav? {
    val start = parseLiveInstant(startTime) ?: return null
    return GuideFav(
        show = GuideShow(
            id = entryId ?: "$followId.$startTime",
            title = title,
            start = start,
            end = parseLiveInstant(endTime) ?: (start + 1.hours),
            episode = subtitle,
            synopsis = synopsis,
            imageUrl = imageUrl,
            tint = tint,
            recordable = source == LiveFollowAiring.Tuner && entryId != null,
        ),
        channelId = channelId,
        channelName = channelName,
        channelLogo = channelLogo,
        followed = true,
    )
}

/** What is usually on around now first, then the shows watched again and again that are on air. */
internal fun learnedFavs(onNow: LiveOnNow?): List<GuideFav> {
    val groups = onNow?.groups.orEmpty().associateBy { it.key }
    return (groups["usual"]?.items.orEmpty() + groups["series"]?.items.orEmpty())
        .distinctBy { it.channel.id }
        .mapNotNull { item ->
            GuideFav(item.guide.toShow() ?: return@mapNotNull null, item.channel.id, item.channel.name, item.channel.logoUrl, followed = false)
        }
}
