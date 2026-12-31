package dev.kobbler.app.ui.dashboard.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.UpNextItem
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.WideCard
import dev.kobbler.app.ui.components.remainingLabel
import dev.kobbler.app.ui.offline.continueAvailableOffline
import dev.kobbler.app.ui.offline.continueStreams

@Composable
internal fun UpNextCard(item: UpNextItem, api: KobblerApi, onHide: (String) -> Unit, onClick: () -> Unit, modifier: Modifier = Modifier) {
    WideCard(
        title = item.title,
        subtitle = listOfNotNull(item.subtitle, item.remainingSeconds?.takeIf { item.started }?.let(::remainingLabel)).joinToString(" · ").ifEmpty { null },
        imageUrl = item.mediaArtUrl.orEmpty(),
        backdropUrl = item.backdropUrl,
        logoUrl = item.logoUrl,
        progress = item.progress ?: 0f,
        accentColor = KobappTheme.colors.accentForMediaType(item.mediaType),
        offline = continueAvailableOffline(item.mediaType, item.mediaId),
        streams = continueStreams(item.mediaType, item.mediaId, item.inLibrary),
        onClick = onClick,
        actions = rememberUpNextActions(item, api, onHide),
        modifier = modifier,
    )
}
