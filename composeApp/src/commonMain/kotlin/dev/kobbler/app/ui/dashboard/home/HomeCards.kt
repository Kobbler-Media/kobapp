package dev.kobbler.app.ui.dashboard.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.kobbler.app.data.DiscoverItem
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.PosterCard
import dev.kobbler.app.ui.components.WideCard
import dev.kobbler.app.data.localToday
import dev.kobbler.app.ui.detail.tvshow.shortDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.monthsUntil

internal fun releasedLabel(date: LocalDate, today: LocalDate): String = when {
    date > today -> shortDate(date, today)
    date == today -> "Today"
    date.daysUntil(today) == 1 -> "Yesterday"
    date.monthsUntil(today) == 0 -> "${date.daysUntil(today)} days ago"
    date.monthsUntil(today) == 1 -> "1 month ago"
    date.monthsUntil(today) < 12 -> "${date.monthsUntil(today)} months ago"
    else -> "${date.year}"
}

@Composable
internal fun DiscoverPoster(
    item: DiscoverItem,
    sectionKey: String,
    api: KobblerApi,
    wantScope: CoroutineScope,
    onClick: (DiscoverItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val card = rememberDiscoverCard(item, api, wantScope, onClick)
    PosterCard(
        title = item.title,
        imageUrl = item.posterUrl,
        subtitle = when (item.mediaType) {
            "book" -> item.authors.firstOrNull() ?: ""
            else -> item.releaseDate?.let { releasedLabel(it, localToday()) } ?: item.year?.toString() ?: ""
        },
        score = item.rating.takeIf { item.mediaType != "book" && item.releaseDate != null },
        accentColor = KobappTheme.colors.accentForSection(sectionKey),
        statusBadge = card.status,
        contextMenuItems = card.menu,
        onClick = { onClick(item) },
        modifier = modifier,
    )
}

@Composable
internal fun LiveCardView(card: LiveCard, onClick: (LiveCard) -> Unit, modifier: Modifier = Modifier) {
    val colors = KobappTheme.colors
    WideCard(
        title = card.title,
        subtitle = card.facts,
        imageUrl = card.imageUrl.orEmpty(),
        progress = 0f,
        accentColor = if (card.iptv == null) colors.accLive else colors.accIptv,
        onClick = { onClick(card) },
        modifier = modifier,
    )
}
