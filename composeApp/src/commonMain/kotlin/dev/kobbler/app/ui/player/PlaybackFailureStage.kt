package dev.kobbler.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.navigation.InterceptBack
import dev.kobbler.kobplayer.Player
import kotlinx.coroutines.launch

/** Whether the fullscreen player is up to draw the failure over its own last frame. */
fun GlobalPlayerState.failureShowsInPlayer(hasPlayer: Boolean): Boolean =
    hasPlayer && isFullscreen && castSession == null && mediaId != null && mediaType != null

/** The player's place for a failure that came before there was a player to show it. */
@Composable
fun PlaybackFailureStage(state: GlobalPlayerState, player: Player?, api: KobblerApi?) = PlaybackFailurePanel(state, player, api, overPicture = false)

/** Over the last frame, or over the film's art when there never was one. */
@Composable
internal fun PlaybackFailurePanel(state: GlobalPlayerState, player: Player?, api: KobblerApi?, overPicture: Boolean, waysOut: List<WayOut> = emptyList()) {
    val error = state.loadingError ?: return
    val help = state.failureHelp
    // Outlives the panel: a retry clears the error, which takes the panel down with it.
    val scope = state.teardownScope
    val dismiss = {
        state.loadingError = null
        if (player != null && api != null && state.isActive) state.stop(player, api, scope)
    }
    InterceptBack(enabled = true, onBack = dismiss)
    Box(Modifier.fillMaxSize().then(if (overPicture) Modifier else Modifier.background(KobappTheme.colors.bg))) {
        if (!overPicture) StartArt(state)
        PlaybackErrorPanel(
            title = if (state.mediaType == "livetv" || state.mediaType == "iptv") "Couldn't tune in" else "Couldn't play this",
            name = state.title.takeIf { it.isNotBlank() },
            logoUrl = state.logoUrl,
            reason = help?.summary ?: playbackFailureSummary(null),
            details = error,
            onBack = dismiss,
            shaded = overPicture,
            // A debrid stream has no session to mint again: its way forward is another source.
            onRetry = if (player != null && api != null && state.canRecoverSession) {
                { scope.launch { state.retryPlayback(player, api) } }
            } else null,
            onTryAnother = help?.alternatives?.firstOrNull()?.let { next -> help.onPickAlternative?.let { pick -> { pick(next) } } },
            onChooseStream = state.chooseInstead?.let { choose ->
                {
                    state.loadingError = null
                    choose()
                }
            },
            want = help?.want,
            reportStatus = state.reportStatus,
            onRetryReport = api?.let { client -> { scope.launch { state.submitReport(client, error) } } },
            waysOut = waysOut,
        )
    }
}
