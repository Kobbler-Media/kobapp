package dev.kobbler.app.ui.player

import dev.kobbler.app.data.KobblerApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

/** [watchPlayback], returned once both its collectors listen: a start asked for before then is lost. */
internal suspend fun CoroutineScope.launchWatching(
    gps: GlobalPlayerState,
    player: FakePlayer,
    api: KobblerApi,
    context: CoroutineContext = EmptyCoroutineContext,
): Job = launch(context) { gps.watchPlayback(player, api) }.also {
    gps.startRequests.subscriptionCount.first { it >= 2 }
}
