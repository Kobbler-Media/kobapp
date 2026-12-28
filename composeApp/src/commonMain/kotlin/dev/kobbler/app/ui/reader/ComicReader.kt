package dev.kobbler.app.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import dev.kobbler.app.data.Book
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.components.KobButton
import dev.kobbler.app.ui.components.KobButtonStyle
import dev.kobbler.app.ui.components.rememberZoomState
import dev.kobbler.app.ui.components.zoomable
import dev.kobbler.app.ui.components.zoomed
import dev.kobbler.kobfocus.focusKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private const val PAGE_PREFETCH = 2
private const val PAGE_CACHE_SIZE = 2 * PAGE_PREFETCH + 3
private const val SCROLL_STEP = 0.8f
private const val FALLBACK_PAGE_ASPECT = 2f / 3f

@Composable
fun ComicReader(
    book: Book,
    api: KobblerApi,
    onBack: () -> Unit,
) {
    var source by remember { mutableStateOf<ComicSource?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(book.id) {
        loading = true
        error = null
        val result = try {
            loadComic(book, api)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ComicLoadResult.Failed(e.message ?: "Failed to load comic")
        }
        when (result) {
            is ComicLoadResult.Ready -> source = result.source
            is ComicLoadResult.Failed -> error = result.message
        }
        loading = false
    }

    // The archive stays open for the whole reading session — pages are inflated from it
    // on demand rather than up front — so it must be closed on the way out.
    DisposableEffect(source) {
        val open = source
        onDispose { open?.close() }
    }

    val colors = KobappTheme.colors
    val type = KobappTheme.type
    val dimens = KobappTheme.dimens

    Box(Modifier.fillMaxSize().background(colors.bg)) {
        val current = source
        when {
            loading -> {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = colors.textHi,
                )
            }
            error != null -> {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(dimens.s6),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(error!!, color = colors.textHi, style = type.body)
                    Spacer(Modifier.height(dimens.s4))
                    KobButton(text = "Go Back", onClick = onBack, style = KobButtonStyle.Default, modifier = Modifier.focusKey("back"))
                }
            }
            current != null -> ComicPager(book = book, source = current, onBack = onBack)
        }
    }
}

@Composable
internal fun ComicPager(
    book: Book,
    source: ComicSource,
    onBack: () -> Unit,
) {
    val colors = KobappTheme.colors
    val formFactor = LocalFormFactor.current
    val listState = rememberLazyListState()
    val pageCache = remember(source) { ComicPageCache(source, PAGE_CACHE_SIZE) }
    // Learned from the first decoded page and then left alone: comics are uniform, and a
    // spread that disagrees must not be allowed to relayout the whole list.
    var pageAspect by remember(source) { mutableFloatStateOf(0f) }

    val zoom = rememberZoomState()
    val nav = rememberReaderNavState(
        keyNav = formFactor != FormFactor.Phone,
        immersive = true,
        holdChrome = false,
        startsWithChrome = formFactor != FormFactor.TV,
    )

    val currentPage by remember(source) {
        derivedStateOf { listState.firstVisibleItemIndex.coerceIn(0, (source.pageCount - 1).coerceAtLeast(0)) }
    }

    val scope = rememberCoroutineScope()

    LaunchedEffect(pageCache, currentPage) {
        pageCache.load(((currentPage - PAGE_PREFETCH)..(currentPage + PAGE_PREFETCH)).toList(), currentPage)
    }
    LaunchedEffect(nav) { nav.focusPage() }

    val hasThumbnails = source.pageCount > 1
    val actionFor = { key: ReaderKey -> comicKeyAction(key, nav.zone, nav.chromeVisible, hasThumbnails) }
    val onAction: (ReaderKeyAction) -> Boolean = { action ->
        // Turned at once, not animated: a second press mid-animation would count from the old page.
        fun turn(to: Int) = scope.launch { listState.scrollToItem(to.coerceIn(0, source.pageCount - 1)) }
        fun scroll(by: Float) = scope.launch { listState.animateScrollBy(by * listState.layoutInfo.viewportSize.height) }
        when (action) {
            ReaderKeyAction.PrevPage -> { turn(currentPage - 1); true }
            ReaderKeyAction.NextPage -> { turn(currentPage + 1); true }
            ReaderKeyAction.ScrollUp -> { scroll(-SCROLL_STEP); true }
            ReaderKeyAction.ScrollDown -> { scroll(SCROLL_STEP); true }
            else -> false
        }
    }
    ReaderBackHandler(nav, actionFor, onAction)

    Box(
        Modifier
            .fillMaxSize()
            .readerKeyNav(nav, actionFor, onAction)
            .zoomable(zoom, onTap = { nav.toggleChrome() }, onChange = nav::poke)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .zoomed(zoom),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            items(source.pageCount, key = { it }) { index ->
                val bytes = pageCache[index]
                // Until it is decoded a page takes a page-shaped slot, so streaming does not make
                // the list jump under the reader's thumb.
                val slot = Modifier.fillMaxWidth().aspectRatio(if (pageAspect > 0f) pageAspect else FALLBACK_PAGE_ASPECT)
                if (bytes == null) {
                    Box(slot.background(colors.elev1))
                } else {
                    var decoded by remember(bytes) { mutableStateOf(false) }
                    val context = LocalPlatformContext.current
                    val request = remember(bytes) {
                        ImageRequest.Builder(context).data(bytes).memoryCacheKey("comic:${book.id}:$index").build()
                    }
                    AsyncImage(
                        model = request,
                        contentDescription = null,
                        contentScale = ContentScale.FillWidth,
                        modifier = if (decoded) Modifier.fillMaxWidth() else slot,
                        onSuccess = { state ->
                            decoded = true
                            if (pageAspect <= 0f) {
                                val size = state.painter.intrinsicSize
                                if (size.width > 0f && size.height > 0f) pageAspect = size.width / size.height
                            }
                        },
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = nav.chromeVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter).readerZone(nav, ReaderZone.TopBar),
        ) {
            ComicTopBar(book.title, currentPage + 1, source.pageCount, entryFocus = nav.topBarFocus, onBack = onBack)
        }

        AnimatedVisibility(
            visible = nav.chromeVisible && hasThumbnails,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).readerZone(nav, ReaderZone.BottomBar),
        ) {
            ComicThumbnails(
                source = source,
                cacheKey = { "comic:${book.id}:$it:thumb" },
                currentPage = currentPage,
                entryFocus = nav.bottomBarFocus,
                onSelect = { page ->
                    scope.launch { listState.animateScrollToItem(page) }
                    nav.poke()
                },
            )
        }
    }
}
