package dev.kobbler.app.ui.dashboard.home

import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import dev.kobbler.app.data.ContinueItem
import dev.kobbler.app.data.DiscoverItem
import dev.kobbler.app.data.MediaType
import dev.kobbler.app.data.RecentlyAddedItem
import dev.kobbler.app.data.UpNextItem
import dev.kobbler.app.data.UpcomingItem
import dev.kobbler.app.ui.components.Spotlight
import dev.kobbler.app.ui.components.playLabel
import dev.kobbler.app.ui.components.remainingLabel
import dev.kobbler.app.ui.components.spotlight
import dev.kobbler.app.ui.offline.continueStreams

/** What pressing each kind of card on Home does. */
internal class HomeOpens(
    val play: (ContinueItem) -> Unit,
    val details: (ContinueItem) -> Unit,
    val recent: (RecentlyAddedItem) -> Unit,
    val discover: (DiscoverItem) -> Unit,
    val live: (LiveCard) -> Unit,
    val upcoming: (UpcomingItem) -> Unit,
)

internal class HeroButton(val label: String, val icon: ImageVector, val onClick: () -> Unit)

/** The title the top of Home is about, and what can be done with it from there. */
internal class HomeHero(
    val about: Spotlight,
    val lead: HeroButton,
    val details: HeroButton? = null,
    val progress: Float? = null,
    val remaining: String? = null,
)

@Composable
internal fun homeHero(subject: Spotlight?, upNext: List<UpNextItem>, focusedId: String?, rows: List<HomeRow>, on: HomeOpens): HomeHero? {
    val focused = upNext.firstOrNull { it.mediaId == focusedId }
    val queued = focused?.takeIf { it.spotlight() == subject } ?: upNext.firstOrNull { it.spotlight() == subject }
    if (queued == null && subject != null) {
        rows.firstNotNullOfOrNull { it.opening(subject, on) }?.let { return HomeHero(subject, HeroButton("More info", Icons.Outlined.Info, it)) }
    }
    val item = queued ?: focused ?: upNext.firstOrNull() ?: return null
    val streams = continueStreams(item.mediaType, item.mediaId, item.inLibrary)
    return HomeHero(
        about = item.spotlight(),
        lead = HeroButton(
            label = when (item.mediaType) {
                MediaType.Audiobook -> "Listen"
                MediaType.Book -> "Read"
                else -> playLabel(item.started, streams)
            },
            icon = Icons.Outlined.PlayArrow,
            onClick = { item.source?.let(on.play) },
        ),
        details = HeroButton(detailsLabel(item.mediaType), Icons.Outlined.Info) { item.source?.let(on.details) },
        progress = item.progress,
        remaining = item.progress?.let { fraction -> item.remainingSeconds?.let(::remainingLabel) ?: "${(fraction * 100).toInt()}%" },
    )
}

private fun Spotlight.sameTitleAs(other: Spotlight) = copy(eyebrow = null) == other.copy(eyebrow = null)

private fun HomeRow.opening(spot: Spotlight, on: HomeOpens): (() -> Unit)? {
    fun <T> List<T>.opens(of: (T) -> Spotlight, open: (T) -> Unit) = firstOrNull { of(it).sameTitleAs(spot) }?.let { { open(it) } }
    return when (this) {
        is HomeRow.Continue -> queue.items.opens({ it.spotlight() }) { it.source?.let(on.details) }
        is HomeRow.Upcoming -> queue.items.opens({ it.spotlight() }, on.upcoming)
        is HomeRow.Posters -> items.opens({ it.spotlight() }, on.recent)
        is HomeRow.Stremio -> items.opens({ it.item.spotlight() }) { on.discover(it.item) }
        is HomeRow.ForYou -> items.opens({ it.item.spotlight() }) { on.discover(it.item) }
        is HomeRow.Discover -> section.items.opens({ it.spotlight() }, on.discover)
        is HomeRow.Browse -> null
        is HomeRow.Live -> items.opens({ it.spotlight() }, on.live)
    }
}

internal fun detailsLabel(mediaType: MediaType) = when (mediaType) {
    MediaType.TvShow -> "Episodes"
    MediaType.SportsEvent -> "Event"
    MediaType.Book, MediaType.Audiobook -> "Book details"
    MediaType.Movie -> "Details"
}
