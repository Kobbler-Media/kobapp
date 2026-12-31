package dev.kobbler.app.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Theaters
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.material3.Text
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import dev.kobbler.app.theme.KobappTheme
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.TitleExtras
import dev.kobbler.app.data.TitleScores
import dev.kobbler.app.data.Trailer
import dev.kobbler.app.ui.components.Async
import dev.kobbler.app.ui.components.MediaCarousel
import dev.kobbler.app.ui.components.rememberCached
import dev.kobbler.app.ui.dashboard.home.DiscoverPoster
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.focusKeyGroup

private val NoExtras = TitleExtras()

@Composable
internal fun rememberTitleExtras(api: KobblerApi?, mediaType: String, tmdbId: String?): TitleExtras {
    if (api == null || tmdbId == null) return NoExtras
    val (state, _) = rememberCached("title-extras-$mediaType-$tmdbId", api) { api.getTitleExtras(mediaType, tmdbId) }
    return (state as? Async.Ready)?.value ?: NoExtras
}

@Composable
internal fun ExtraRails(extras: TitleExtras, api: KobblerApi, gutter: Dp, modifier: Modifier = Modifier) {
    val links = LocalTitleLinks.current ?: return
    val scope = rememberCoroutineScope()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(28.dp)) {
        extras.rows.forEach { row ->
            MediaCarousel(
                title = row.title,
                bleedStart = gutter,
                modifier = Modifier.padding(horizontal = gutter).focusKeyGroup("extras.${row.title}"),
            ) {
                items(row.items, key = { "${it.mediaType}.${it.providerId}" }) { item ->
                    // In a series the year tells the films apart; a release day would leave it out.
                    DiscoverPoster(
                        item.copy(releaseDate = null), item.mediaType, api, scope, links::title,
                        Modifier.focusKey("${item.mediaType}.${item.providerId}"),
                    )
                }
            }
        }
    }
}

internal fun scoreFacts(scores: TitleScores?): Array<(@Composable () -> Unit)?> = arrayOf(
    scores?.imdb?.let { scoreFact("IMDb", "$it") },
    scores?.rottenTomatoes?.let { scoreFact("Rotten Tomatoes", "$it%") },
)

private fun scoreFact(from: String, score: String): @Composable () -> Unit = {
    val colors = KobappTheme.colors
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = colors.textMd)) { append("$from ") }
            withStyle(SpanStyle(color = colors.textHi, fontWeight = FontWeight.SemiBold)) { append(score) }
        },
        style = KobappTheme.type.bodySm,
    )
}

/** The trailer sits with the ways to watch, ahead of the lists and settings, and never leads. */
@Composable
internal fun List<RowAction>.withTrailer(trailer: Trailer?, toast: ToastState?): List<RowAction> {
    val uris = LocalUriHandler.current
    if (trailer == null) return this
    val action = RowAction("trailer", "Trailer", Icons.Outlined.Theaters, {
        runCatching { uris.openUri(trailer.url) }.onFailure { toast?.show("Nothing here can open the trailer") }
    })
    val at = indexOfFirst { it.key == "watchlist" }.takeIf { it > 0 } ?: size
    return take(at) + action + drop(at)
}
