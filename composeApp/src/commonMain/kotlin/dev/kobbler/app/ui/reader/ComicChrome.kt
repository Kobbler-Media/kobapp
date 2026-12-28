package dev.kobbler.app.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.LabelledIconButton
import dev.kobbler.app.ui.components.tvAutoGlow
import dev.kobbler.app.ui.safeBottomPadding
import dev.kobbler.app.ui.safeTopPadding
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.focusKeyGroup
import kotlinx.coroutines.flow.distinctUntilChanged

private const val THUMB_CACHE_SIZE = 24

// 48x64dp thumbnails at up to 2x density; the pages behind them are full scans.
private const val ThumbDecodeWidthPx = 96
private const val ThumbDecodeHeightPx = 128

@Composable
internal fun ComicTopBar(title: String, page: Int, total: Int, entryFocus: FocusRequester, onBack: () -> Unit) {
    val colors = KobappTheme.colors
    val gutter = KobappTheme.dimens.s4
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bg.copy(alpha = 0.8f))
            .safeTopPadding()
            .padding(horizontal = gutter, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LabelledIconButton(Icons.AutoMirrored.Outlined.ArrowBack, "Back", onBack, Modifier.focusKey("back", focusRequester = entryFocus))
        Spacer(Modifier.width(gutter))
        Text(title, style = KobappTheme.type.h3, color = colors.textHi, maxLines = 1, modifier = Modifier.weight(1f))
        Text("$page / $total", style = KobappTheme.type.bodySm, color = colors.textMd)
    }
}

@Composable
internal fun ComicThumbnails(
    source: ComicSource,
    cacheKey: (Int) -> String,
    currentPage: Int,
    entryFocus: FocusRequester,
    onSelect: (Int) -> Unit,
) {
    val dimens = KobappTheme.dimens
    val cache = remember(source) { ComicPageCache(source, THUMB_CACHE_SIZE) }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = currentPage)
    LaunchedEffect(cache, state) {
        snapshotFlow { state.layoutInfo.visibleItemsInfo.map { it.index } }
            .distinctUntilChanged()
            .collect { visible -> cache.load(visible) }
    }
    LaunchedEffect(currentPage) { state.animateScrollToItem(currentPage) }
    LazyRow(
        state = state,
        horizontalArrangement = Arrangement.spacedBy(dimens.s2),
        modifier = Modifier
            .focusKeyGroup("pages")
            .fillMaxWidth()
            .background(KobappTheme.colors.bg.copy(alpha = 0.8f))
            .safeBottomPadding()
            .padding(horizontal = dimens.s4, vertical = 10.dp)
            .height(64.dp),
    ) {
        items(source.pageCount, key = { it }) { index ->
            val ownFocus = remember { FocusRequester() }
            Thumbnail(
                page = index + 1,
                bytes = cache[index],
                cacheKey = cacheKey(index),
                active = index == currentPage,
                onClick = { onSelect(index) },
                modifier = Modifier.focusKey("$index", focusRequester = if (index == currentPage) entryFocus else ownFocus),
            )
        }
    }
}

@Composable
private fun Thumbnail(page: Int, bytes: ByteArray?, cacheKey: String, active: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier
            .height(64.dp)
            .width(48.dp)
            .tvAutoGlow(cornerRadiusDp = 4f, scale = 1.08f)
            .clip(shape)
            .border(if (active) 2.dp else 1.dp, if (active) KobappTheme.accent else KobappTheme.colors.lineSoft, shape)
            .semantics { contentDescription = "Page $page" }
            .clickable(onClick = onClick),
    ) {
        if (bytes == null) return@Box
        val context = LocalPlatformContext.current
        val request = remember(bytes) {
            ImageRequest.Builder(context)
                .data(bytes)
                .memoryCacheKey(cacheKey)
                .size(ThumbDecodeWidthPx, ThumbDecodeHeightPx)
                .build()
        }
        AsyncImage(model = request, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}
