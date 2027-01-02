package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.DiscoverItem
import dev.kobbler.app.data.IptvChannel
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LibraryStatus
import dev.kobbler.app.data.LiveChannel
import dev.kobbler.app.data.SearchHitDto
import dev.kobbler.app.data.WallItem
import dev.kobbler.app.data.isWantedStatus
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.KobChip
import dev.kobbler.app.ui.components.KobChipStyle
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.components.PosterCard
import dev.kobbler.app.ui.components.SectionHeading
import dev.kobbler.app.ui.dashboard.home.rememberDiscoverCard
import dev.kobbler.kobfocus.focusKey
import kotlinx.coroutines.CoroutineScope

/** What of a list of rows is read before asking for the rest of it, by narrowing to its scope. */
private const val RowsInAll = 6

internal class SearchOpens(
    val hit: (SearchHitDto) -> Unit,
    val title: (DiscoverItem) -> Unit,
    val live: (LiveChannel) -> Unit,
    val iptv: (IptvChannel) -> Unit,
    val scope: (SearchScope) -> Unit,
)

internal fun LazyGridScope.fullWidthItem(key: Any, content: @Composable LazyGridItemScope.() -> Unit) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }, content = content)

internal fun LazyGridScope.searchWallItems(wall: SearchWall, scope: SearchScope, api: KobblerApi, wantScope: CoroutineScope, opens: SearchOpens) {
    items(wall.titles, key = { it.focusKey }) { WallPoster(it, api, wantScope, opens) }
    if (wall.parts.isNotEmpty()) {
        val shown = wall.parts.shownIn(scope)
        heading("Seasons and episodes", more = wall.parts.size > shown.size) { opens.scope(SearchScope.Tv) }
        items(shown, key = { it.focusKey }, span = { resultRowSpan() }) { hit ->
            SearchResultRow(hit, api.apiUrl, typeAccent(hit.kindShown, KobappTheme.colors), hit.focusKey) { opens.hit(hit) }
        }
    }
    wall.late.forEach { results ->
        when (results) {
            is LateResults.Titles -> {
                heading(results.source.failed)
                items(results.items, key = { "late.${it.focusKey}" }) { WallPoster(WallItem.Known(it), api, wantScope, opens) }
            }
            is LateResults.Live -> {
                val airings = results.results.airings.shownIn(scope)
                heading("On TV now and soon", more = results.results.airings.size > airings.size) { opens.scope(SearchScope.LiveTv) }
                liveChannelRows(results.results.channels, opens.live)
                liveAiringRows(airings) { opens.live(it.channel) }
            }
            is LateResults.Iptv -> {
                heading("IPTV channels")
                iptvChannelRows(results.channels, opens.iptv)
            }
        }
    }
}

/** Where the grid puts the first title found late, counting what [searchWallItems] puts before it. */
internal fun SearchWall.firstLateItem(scope: SearchScope): Int =
    titles.size + (if (parts.isEmpty()) 0 else 1 + parts.shownIn(scope).size) +
        late.takeWhile { it !is LateResults.Titles }.sumOf {
            1 + when (it) {
                is LateResults.Titles -> 0
                is LateResults.Live -> it.results.channels.size + it.results.airings.shownIn(scope).size
                is LateResults.Iptv -> it.channels.size
            }
        }

private fun <T> List<T>.shownIn(scope: SearchScope): List<T> = if (scope == SearchScope.All) take(RowsInAll) else this

private fun LazyGridScope.heading(title: String, more: Boolean = false, onMore: () -> Unit = {}) =
    fullWidthItem(key = "head.$title") {
        SectionHeading(title, Modifier.padding(top = 12.dp), onSeeAll = onMore.takeIf { more })
    }

@Composable
internal fun WallPoster(entry: WallItem, api: KobblerApi, wantScope: CoroutineScope, opens: SearchOpens) {
    val accent = typeAccent(entry.kind, KobappTheme.colors)
    when (entry) {
        is WallItem.Library -> PosterCard(
            title = entry.hit.resolvedTitle(),
            imageUrl = entry.hit.resolvedImageUrl(api.apiUrl).orEmpty(),
            subtitle = listOfNotNull(entry.hit.authors?.firstOrNull() ?: entry.hit.year?.toString(), kindName(entry.kind)).joinToString(" · "),
            accentColor = accent,
            statusBadge = entry.hit.libraryStatus,
            onClick = { opens.hit(entry.hit) },
            modifier = Modifier.focusKey(entry.focusKey),
        )
        is WallItem.Known -> {
            val card = rememberDiscoverCard(entry.item, api, wantScope, opens.title)
            PosterCard(
                title = entry.item.title,
                imageUrl = entry.item.posterUrl,
                subtitle = listOfNotNull(entry.item.authors.firstOrNull() ?: entry.item.year?.toString(), kindName(entry.kind)).joinToString(" · "),
                accentColor = accent,
                statusBadge = card.status,
                contextMenuItems = card.menu,
                onClick = { opens.title(entry.item) },
                modifier = Modifier.focusKey(entry.focusKey),
            )
        }
    }
}

private val SearchHitDto.libraryStatus: LibraryStatus?
    get() = when {
        isInLibrary == true -> LibraryStatus.InLibrary
        isWantedStatus(wantStatus) -> LibraryStatus.Wanted
        else -> null
    }

/** What the slower sources are doing, over the wall where it is seen: their titles land under it. Its height never changes. */
@Composable
internal fun SearchLateLine(checking: Boolean, found: Int, failed: Boolean, onJump: () -> Unit, modifier: Modifier = Modifier) {
    val colors = KobappTheme.colors
    Row(
        modifier = modifier.height(34.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (found > 0) {
            KobChip(
                text = "$found more found",
                style = KobChipStyle.AccentTint,
                leading = { Icon(Lucide.ArrowDown, contentDescription = null, modifier = Modifier.size(14.dp)) },
                onClick = onJump,
                modifier = Modifier.focusKey("late", entryEligible = false),
            )
        }
        if (checking) {
            CircularProgressIndicator(
                Modifier.size(16.dp).semantics { contentDescription = "Checking for more titles" },
                strokeWidth = 2.dp,
                color = colors.textLo,
            )
        } else if (failed) {
            Text("Couldn't check everywhere", style = KobappTheme.type.caption, color = colors.warn)
        }
    }
}

@Composable
internal fun SearchFailureLine(source: SearchSource, message: String) =
    Text("${source.failed}: $message", style = KobappTheme.type.caption, color = KobappTheme.colors.warn, modifier = Modifier.padding(vertical = 8.dp))
