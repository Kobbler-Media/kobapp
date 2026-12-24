package dev.kobbler.app.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import dev.kobbler.app.data.KobblerApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** Hands back what is held on the server. The job ends once it has gone, for whoever needs the tuner or the provider's one connection next. */
internal fun GlobalPlayerState.releaseSessions(api: KobblerApi, scope: CoroutineScope = teardownScope): Job {
    val title = sessionId
    val tune = liveSessionId
    sessionId = null
    liveSessionId = null
    return scope.launch {
        if (title != null) launch { api.closeSession(title) }
        if (tune != null) launch { api.closeLiveSession(tune) }
    }
}

/** A tune that landed after its viewer had gone elsewhere. One still in use was only moved to another channel. */
internal fun GlobalPlayerState.dropTune(api: KobblerApi, sid: String) {
    if (sid != liveSessionId) teardownScope.launch { api.closeLiveSession(sid) }
}

internal fun GlobalPlayerState.dropSession(api: KobblerApi, sid: String) {
    if (sid != sessionId) teardownScope.launch { api.closeSession(sid) }
}

/** Everything the server is owed when the app itself is going. */
internal suspend fun GlobalPlayerState.leave(api: KobblerApi) = coroutineScope {
    watched?.take(liveTimeshift)?.let { launch { api.reportLiveWatch(it) } }
    releaseSessions(api).join()
}

/** Android takes the activity away without closing the player first, when its task is swiped off. */
@Composable
internal fun ReleaseSessionsOnLeave(gps: GlobalPlayerState, api: KobblerApi) {
    val current by rememberUpdatedState(api)
    DisposableEffect(gps) { onDispose { gps.teardownScope.launch { gps.leave(current) } } }
}
