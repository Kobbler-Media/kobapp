package dev.kobbler.app.ui.player

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.ui.player.ThumbnailFetch.Changed
import dev.kobbler.app.ui.player.ThumbnailFetch.Failed
import dev.kobbler.app.ui.player.ThumbnailFetch.Gone
import dev.kobbler.app.ui.player.ThumbnailFetch.Unchanged
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** The session's preview frames. A live or still-analysed title keeps growing them, so its list is re-read. */
@Composable
internal fun rememberThumbnailCues(state: GlobalPlayerState, api: KobblerApi): List<ThumbnailCue> {
    var cues by remember { mutableStateOf<List<ThumbnailCue>>(emptyList()) }
    LaunchedEffect(state.thumbnailsUrl, state.isLive) {
        val url = state.thumbnailsUrl
        if (url == null) {
            cues = emptyList()
            return@LaunchedEffect
        }
        val authToken = api.authHeaders["Authorization"]?.removePrefix("Bearer ") ?: ""
        val baseUrl = thumbnailVttBaseUrl(url)
        val poll = ThumbnailPoll(live = state.isLive)
        var lastVtt: String? = null
        while (true) {
            val fetch = when (val resp = fetchThumbnailVtt(url, api.httpClient, authToken)) {
                VttResponse.Gone -> ThumbnailFetch.Gone
                VttResponse.Failed -> ThumbnailFetch.Failed
                is VttResponse.Text -> if (resp.body == lastVtt) {
                    ThumbnailFetch.Unchanged
                } else {
                    cues = withContext(Dispatchers.Default) { parseThumbnailVttText(resp.body, baseUrl) }
                    lastVtt = resp.body
                    ThumbnailFetch.Changed
                }
            }
            delay(poll.after(fetch) ?: return@LaunchedEffect)
        }
    }
    LaunchedEffect(state.sessionId, state.thumbnailsUrl) {
        val sid = state.sessionId ?: return@LaunchedEffect
        if (state.thumbnailsUrl != null) return@LaunchedEffect
        awaitThumbnails(probe = { api.checkThumbnailsReady(sid) })?.let { state.thumbnailsUrl = it }
    }
    return cues
}
