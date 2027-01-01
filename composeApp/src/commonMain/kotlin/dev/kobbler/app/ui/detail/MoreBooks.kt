package dev.kobbler.app.ui.detail

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.Book
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.components.Async
import dev.kobbler.app.ui.components.MediaCarousel
import dev.kobbler.app.ui.components.PosterCard
import dev.kobbler.app.ui.components.rememberCached
import dev.kobbler.app.ui.offline.bookAvailableOffline
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.focusKeyGroup

/** The next of its series and others by its author, which the server picks from the library. */
@Composable
internal fun MoreBooks(book: Book, api: KobblerApi, accent: Color, gutter: Dp, onOpen: (String) -> Unit) {
    if (!book.isInLibrary) return
    val (state, _) = rememberCached("more-books-${book.id}", api) { api.getBookRecommendations(book.id) }
    val more = (state as? Async.Ready)?.value.orEmpty().ifEmpty { return }
    Spacer(Modifier.height(detailSectionGap(LocalFormFactor.current)))
    MediaCarousel(
        title = "More like this",
        bleedStart = gutter,
        topGap = 0.dp,
        titleGap = DetailTitleGap,
        modifier = Modifier.padding(horizontal = gutter).focusKeyGroup("more").rowEndsHere(),
    ) {
        items(more, key = { it.id }) {
            PosterCard(
                title = it.title,
                imageUrl = it.coverUrl,
                subtitle = it.author,
                accentColor = accent,
                offline = bookAvailableOffline(it.id),
                onClick = { onOpen(it.id) },
                modifier = Modifier.focusKey("book.${it.id}"),
            )
        }
    }
}
