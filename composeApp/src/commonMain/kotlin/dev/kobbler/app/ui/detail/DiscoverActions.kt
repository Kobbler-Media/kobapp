package dev.kobbler.app.ui.detail

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import dev.kobbler.app.data.DiscoverDetail
import dev.kobbler.app.data.LibraryStatus
import dev.kobbler.app.data.Trailer
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.CardAction
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.components.playLabel
import dev.kobbler.app.ui.player.StreamOutlook

internal class DiscoverStreamAction(val detail: String?, val outlook: StreamOutlook, val play: () -> Unit, val pick: () -> Unit)

@Composable
internal fun DiscoverActions(
    detail: DiscoverDetail,
    accent: Color,
    stream: DiscoverStreamAction?,
    wantLoading: Boolean,
    showWant: Boolean,
    onWant: () -> Unit,
    listLoading: Boolean,
    onAddToList: (() -> Unit)?,
    wide: Boolean,
    modifier: Modifier = Modifier,
    exitDown: FocusRequester? = null,
    refusals: List<CardAction> = emptyList(),
    trailer: Trailer? = null,
) {
    val colors = KobappTheme.colors
    val wantable = showWant && detail.libraryStatus == LibraryStatus.NotInLibrary
    val wantLabel = if (wantLoading) "Adding…" else "Want"
    val nothing = stream?.outlook == StreamOutlook.None
    val actions = buildList {
        if (stream != null) {
            val lead = waitingAction("play", stream.outlook) ?: RowAction("play", playLabel(started = false, streams = true), Lucide.Play, stream.play, detail = stream.detail)
            add(lead.copy(onPickStream = stream.pick.takeUnless { nothing }))
        }
        if (wantable) add(RowAction("want", wantLabel, Lucide.Bookmark, onWant, enabled = !wantLoading, prominent = nothing))
        if (onAddToList != null && detail.libraryStatus == LibraryStatus.NotInLibrary) {
            val label = if (listLoading) "Adding…" else "Watchlist"
            add(RowAction("watchlist", label, Lucide.Plus, onAddToList, enabled = !listLoading && !wantLoading))
        }
        refusals.forEachIndexed { i, (label, refuse, icon) ->
            add(RowAction("refuse.$i", label, icon, refuse))
        }
        if (showWant && detail.libraryStatus == LibraryStatus.Wanted) {
            add(RowAction("want", "Wanted", Lucide.BookmarkFilled, {}, tint = colors.warn))
        }
    }
    DetailActionRow(actions.withTrailer(trailer, toast = null).inTitleRow(wide, hasFile = false), accent, wide, modifier, exitDown)
}
