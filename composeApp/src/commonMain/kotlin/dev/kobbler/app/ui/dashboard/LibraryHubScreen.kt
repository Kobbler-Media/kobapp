package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LibraryStatsDto
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.LocalTopChromeOverlap
import dev.kobbler.app.ui.components.Async
import dev.kobbler.app.ui.components.BrowseHeader
import dev.kobbler.app.ui.components.FocusEdgeSlack
import dev.kobbler.app.ui.components.pageGutter
import dev.kobbler.app.ui.components.rememberCached
import dev.kobbler.app.ui.components.withThousands
import dev.kobbler.app.ui.navigation.Destination
import dev.kobbler.app.ui.scrollsUnderTopChrome

/** A phone's way to every section of the library. */
@Composable
internal fun LibraryHubScreen(
    api: KobblerApi,
    tabs: List<Destination.Tab>,
    onOpen: (Destination.Tab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val (stats, _) = rememberCached("library-stats") { api.getLibraryStats() }
    val counts = (stats as? Async.Ready)?.value
    HubPage(modifier) {
        BrowseHeader(title = "Library", accent = KobappTheme.colors.accHome, compact = true)
        SettingsCard {
            tabs.forEach { tab ->
                SettingsRow(tab.icon, tab.title, key = tab.title, value = counts?.of(tab)?.withThousands(), opens = true) { onOpen(tab) }
            }
        }
    }
}

private fun LibraryStatsDto.of(tab: Destination.Tab): Long? = when (tab) {
    Destination.Tab.Movies -> movies
    Destination.Tab.TvShows -> shows
    Destination.Tab.Sports -> sports
    Destination.Tab.Books -> books
    Destination.Tab.Audiobooks -> audiobooks
    else -> null
}

@Composable
internal fun HubPage(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    val dimens = KobappTheme.dimens
    val scroll = rememberScrollState()
    FocusEdgeSlack {
        Column(
            modifier = modifier
                .scrollsUnderTopChrome(scroll)
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(horizontal = pageGutter())
                .padding(top = dimens.s4 + LocalTopChromeOverlap.current, bottom = dimens.s6)
                .widthIn(max = 720.dp),
            verticalArrangement = Arrangement.spacedBy(dimens.s5),
            content = content,
        )
    }
}
