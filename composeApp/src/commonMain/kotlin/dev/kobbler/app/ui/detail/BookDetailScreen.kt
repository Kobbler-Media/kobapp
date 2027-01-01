package dev.kobbler.app.ui.detail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import dev.kobbler.app.data.Book
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LibraryMedia
import dev.kobbler.app.data.RatedKind
import dev.kobbler.app.data.isWantedStatus
import dev.kobbler.app.offline.OfflineState
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalSection
import dev.kobbler.app.theme.Section
import dev.kobbler.app.ui.components.Async
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.components.rememberCached
import dev.kobbler.app.ui.detail.actions.BookAction
import dev.kobbler.app.ui.detail.actions.BookActionState
import dev.kobbler.app.ui.detail.actions.BookMedium
import dev.kobbler.app.ui.detail.actions.Stage
import dev.kobbler.app.ui.detail.actions.bookActions
import dev.kobbler.app.ui.detail.manage.TitleManage
import dev.kobbler.app.ui.offline.rememberBookDownloads
import dev.kobbler.app.ui.offline.rememberOnline
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

@Composable
fun BookDetailScreen(
    book: Book,
    api: KobblerApi,
    formFactor: FormFactor,
    onBack: () -> Unit,
    onRead: (fromStart: Boolean) -> Unit,
    onListen: (fromStart: Boolean) -> Unit,
    onViewComic: () -> Unit = {},
    onAuthorClick: (String) -> Unit = {},
    onSeriesClick: (String) -> Unit = {},
    onBookClick: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val accent = KobappTheme.colors.accBooks
    val toast = rememberToastState()
    val rating = rememberMyRating(RatedKind.Book, book.id, api, toast)
    val scope = rememberCoroutineScope()
    var wanted by remember(book.id, book.wantStatus) { mutableStateOf(isWantedStatus(book.wantStatus)) }
    val onWant: (Boolean) -> Unit = { want ->
        wanted = want
        scope.launch {
            runCatching { if (want) api.wantBookById(book.id) else api.unwantBook(book.id) }
                .onFailure { wanted = !want }
        }
    }
    // A book with a file has nothing here that its row does not.
    val manage: (@Composable () -> Unit)? = if (book.isInLibrary || !api.canWant || !rememberOnline()) null else {
        { TitleManage(hasFile = false, wanted, onWant, kids = null, replace = null, files = Async.Ready(emptyList())) }
    }
    BookDetailLayout(
        book = book,
        formFactor = formFactor,
        accent = accent,
        onBack = onBack,
        onAuthorClick = onAuthorClick,
        onSeriesClick = onSeriesClick,
        modifier = modifier,
        manage = manage,
        actions = { wide, anchor ->
            ActionRow(
                book = book,
                api = api,
                accent = accent,
                onRead = onRead,
                onListen = onListen,
                onViewComic = onViewComic,
                toast = toast,
                rating = rating,
                wanted = wanted,
                onWant = onWant,
                wide = wide,
                modifier = anchor,
            )
        },
        extras = { gutter -> MoreBooks(book, api, accent, gutter, onBookClick) },
        overlay = { ToastOverlay(toast, Modifier.align(Alignment.BottomCenter)) },
    )
    if (rating != null) MyRatingDialog(rating, book.title)
}

@Composable
private fun ActionRow(
    book: Book,
    api: KobblerApi,
    accent: Color,
    onRead: (fromStart: Boolean) -> Unit,
    onListen: (fromStart: Boolean) -> Unit,
    onViewComic: () -> Unit,
    toast: ToastState,
    rating: MyRatingState?,
    wanted: Boolean,
    onWant: (Boolean) -> Unit,
    wide: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = KobappTheme.colors
    val replace = rememberReplaceFile(
        LibraryMedia.Book,
        book.id.takeIf { book.isInLibrary && (book.formats.isNotEmpty() || book.hasAudiobook) },
        api,
        toast,
    )
    val readable = book.formats.any { it.uppercase() in ReadableFormats }
    val (readPercent, listenPercent, savedFinished) = rememberBookProgress(book, api, readable)
    var finishedHere by remember(book.id) { mutableStateOf<Boolean?>(null) }
    val shelf = rememberShelfPicker(book, api, toast)
    val downloads = rememberBookDownloads(book, accent)
    val scope = rememberCoroutineScope()
    // Opened from Audiobooks, the book is being listened to; anywhere else, read.
    val listenFirst = LocalSection.current == Section.Audio
    val plan = bookActions(
        BookActionState(
            readable = readable,
            comic = book.formats.any { it.uppercase() in ComicFormats },
            audio = book.hasAudiobook,
            listenFirst = listenFirst,
            text = BookMedium(readPercent, downloads.text?.state == OfflineState.Complete, downloads.text != null),
            listening = BookMedium(listenPercent, downloads.audio?.state == OfflineState.Complete, downloads.audio != null),
            offline = !rememberOnline(),
            canDownloadText = downloads.canText,
            canDownloadAudio = downloads.canAudio,
            wantable = !book.isInLibrary && api.canWant,
            wanted = wanted,
            replaceable = replace != null,
            shelvable = true,
            finished = finishedHere ?: savedFinished,
        ),
    )
    val actions = plan.map { action ->
        when (action) {
            is BookAction.Read -> RowAction(
                key = "read",
                caption = if (action.stage == Stage.InProgress) "Resume" else "Read",
                label = when (action.stage) {
                    Stage.Unstarted -> "Read"
                    Stage.InProgress -> "Resume reading"
                    Stage.Finished -> "Read again"
                },
                icon = Lucide.BookOpen,
                onClick = { onRead(action.stage == Stage.Finished) },
                progress = action.progress?.let { (it / 100).toFloat() },
            )
            is BookAction.Listen -> RowAction(
                key = "listen",
                caption = if (action.stage == Stage.InProgress) "Resume" else "Listen",
                label = when (action.stage) {
                    Stage.Unstarted -> "Listen"
                    Stage.InProgress -> "Resume listening"
                    Stage.Finished -> "Listen again"
                },
                icon = Lucide.Headphones,
                onClick = { onListen(action.stage == Stage.Finished) },
                progress = action.progress?.let { (it / 100).toFloat() },
            )
            BookAction.ReadComic -> RowAction("read", "Read", Lucide.BookOpen, onViewComic)
            BookAction.ViewComic -> RowAction("comic", "View comic", Lucide.BookOpen, onViewComic)
            BookAction.DownloadBook -> downloads.textAction
            BookAction.DownloadAudio -> downloads.audioAction
            BookAction.Shelve -> shelfAction(shelf)
            is BookAction.SetFinished -> finishedAction(action.finished) {
                finishedHere = action.finished
                scope.launch {
                    runCatching { api.setBookFinished(book.id, action.finished) }
                        .onSuccess { toast.show(if (action.finished) "Marked as finished" else "Marked as not read") }
                        .onFailure {
                            finishedHere = !action.finished
                            toast.show("Could not update your reading status")
                        }
                }
            }
            BookAction.Replace -> replaceFileAction(replace!!)
            is BookAction.Want -> RowAction(
                key = "want",
                label = if (action.wanted) "Wanted" else "Want",
                icon = if (action.wanted) Lucide.BookmarkFilled else Lucide.Bookmark,
                tint = if (action.wanted) colors.accWanted else null,
                onClick = { if (!action.wanted) onWant(true) },
            )
        }
    }
    if (replace != null) ReplaceFileDialogs(replace, accent)
    ShelfDialog(shelf, accent)
    DetailActionRow((actions + listOfNotNull(rating?.let(::rateAction))).leadThen(wide, "read", "listen", "comic", "want", "shelf", "finished"), accent, wide, modifier)
}

private val ReadableFormats = setOf("EPUB", "KEPUB", "MOBI", "AZW3", "FB2", "PDF")
private val ComicFormats = setOf("CBZ", "CBR")

@Composable
private fun rememberBookProgress(book: Book, api: KobblerApi, readable: Boolean): Triple<Double?, Double?, Boolean?> {
    val (state, _) = rememberCached(DataCache.bookProgressKey(book.id), readable) {
        coroutineScope {
            val read = async { if (readable) api.readerProgressOrNull(book.id)?.progressPercent else null }
            val listen = async { if (book.hasAudiobook) api.getAudioPosition(book.id).progressPercent else null }
            val finished = async { runCatching { api.isBookFinished(book.id) }.getOrNull() }
            Triple(read.await(), listen.await(), finished.await())
        }
    }
    return (state as? Async.Ready)?.value ?: Triple(null, null, null)
}
