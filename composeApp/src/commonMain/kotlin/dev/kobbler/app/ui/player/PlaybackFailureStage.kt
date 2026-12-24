package dev.kobbler.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.FadeInImage
import dev.kobbler.app.ui.components.softenedArt
import dev.kobbler.app.ui.navigation.InterceptBack
import dev.kobbler.kobplayer.Player
import kotlinx.coroutines.launch

/** Whether the fullscreen player is up to draw the failure over its own last frame. */
fun GlobalPlayerState.failureShowsInPlayer(hasPlayer: Boolean): Boolean =
    hasPlayer && isFullscreen && castSession == null && mediaId != null && mediaType != null

/** The player's place for a failure that came before there was a player to show it: the title's art, dimmed. */
@Composable
fun PlaybackFailureStage(state: GlobalPlayerState, player: Player?, api: KobblerApi?) {
    Box(Modifier.fillMaxSize().background(KobappTheme.colors.bg)) {
        (state.backdropUrl ?: state.posterUrl)?.let { art ->
            FadeInImage(softenedArt(art), contentDescription = null, modifier = Modifier.fillMaxSize(), alpha = 0.6f)
        }
        PlaybackFailurePanel(state, player, api)
    }
}

@Composable
internal fun PlaybackFailurePanel(state: GlobalPlayerState, player: Player?, api: KobblerApi?, waysOut: List<WayOut> = emptyList()) {
    val error = state.loadingError ?: return
    val help = state.failureHelp
    // Outlives the panel: a retry clears the error, which takes the panel down with it.
    val scope = state.teardownScope
    val dismiss = {
        state.loadingError = null
        if (player != null && api != null && state.isActive) state.stop(player, api, scope)
    }
    InterceptBack(enabled = true, onBack = dismiss)
    PlaybackErrorPanel(
        title = if (state.mediaType == "livetv" || state.mediaType == "iptv") "Couldn't tune in" else "Couldn't play this",
        eyebrow = state.title.takeIf { it.isNotBlank() },
        reason = help?.summary ?: playbackFailureSummary(null),
        details = error,
        onBack = dismiss,
        // A debrid stream has no session to mint again: its way forward is another source.
        onRetry = if (player != null && api != null && state.canRecoverSession) {
            { scope.launch { state.retryPlayback(player, api) } }
        } else state.onSwitchStream?.let { switchStream ->
            {
                state.loadingError = null
                switchStream()
            }
        },
        want = help?.want,
        alternatives = help?.alternatives.orEmpty(),
        onPickAlternative = { option -> help?.onPickAlternative?.invoke(option) },
        reportStatus = state.reportStatus,
        onRetryReport = api?.let { client -> { scope.launch { state.submitReport(client, error) } } },
        waysOut = waysOut,
    )
}
