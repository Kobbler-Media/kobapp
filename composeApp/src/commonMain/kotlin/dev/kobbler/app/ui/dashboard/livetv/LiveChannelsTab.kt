package dev.kobbler.app.ui.dashboard.livetv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.Dp
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LiveChannel
import dev.kobbler.app.data.LiveFacets
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private const val PageSize = 50

/** Every channel the tuner found, listed or not, with its favourite star. */
@Composable
internal fun LiveChannelsTab(
    api: KobblerApi,
    facets: LiveFacets,
    totalChannels: Int,
    accent: Color,
    gutter: Dp,
    lastChannelId: String?,
    onEntry: (String?) -> Unit,
    onChannelClick: (LiveChannel) -> Unit,
    onWatch: (LiveChannel) -> Unit,
    onFavouritesChanged: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var facet by remember { mutableStateOf<String?>(null) }
    var channels by remember { mutableStateOf<List<LiveChannel>>(emptyList()) }
    var total by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    suspend fun page(offset: Int) = api.getLiveChannels(
        network = facet.takeUnless { it == FavouriteStation },
        enabled = null,
        favourite = true.takeIf { facet == FavouriteStation },
        withNow = true,
        limit = PageSize,
        offset = offset,
    )

    // One pipeline so only the newest facet ever has a request in flight — two racing
    // here let a stale response overwrite a newer one.
    LaunchedEffect(Unit) {
        snapshotFlow { facet }.collectLatest {
            loading = true
            val page = try {
                page(offset = 0)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            channels = page?.channels.orEmpty()
            total = page?.total ?: 0
            loading = false
        }
    }
    val entryKey = (channels.firstOrNull { it.id == lastChannelId } ?: channels.firstOrNull())?.let { "lch.${it.id}" }
    LaunchedEffect(entryKey) { onEntry(entryKey) }

    LiveChannelsList(
        channels = channels,
        total = total,
        loading = loading,
        accent = accent,
        gutter = gutter,
        entryKey = entryKey,
        facetStrip = {
            LiveFacetChips(
                groupKey = "chanfacets",
                facets = facets.network,
                selected = facet,
                accent = accent,
                leading = listOf(
                    "Favourites ${facets.status.firstOrNull { it.value == FavouriteStation }?.count ?: 0}" to FavouriteStation,
                    "All $totalChannels" to null,
                ),
                onSelect = { facet = it },
            )
        },
        onLoadMore = {
            if (!loading && channels.size < total) {
                scope.launch {
                    loading = true
                    runCatching { page(offset = channels.size) }.onSuccess {
                        channels = channels + it.channels
                        total = it.total
                    }
                    loading = false
                }
            }
        },
        onChannelClick = onChannelClick,
        onWatch = onWatch,
        onToggleFavourite = { channel ->
            scope.launch {
                runCatching { api.setLiveChannelFavourite(channel.id, !channel.favourite) }.onSuccess {
                    channels = channels.map { if (it.id == channel.id) it.copy(favourite = !channel.favourite) else it }
                    onFavouritesChanged()
                }
            }
        },
    )
}
