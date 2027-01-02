package dev.kobbler.app.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.kobplayer.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine

/** Follows playback too, not only the leaving: a title still opening then would start behind the home screen. */
@Composable
internal fun PauseOutOfSight(player: Player, state: GlobalPlayerState, api: KobblerApi, scope: CoroutineScope) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(player, lifecycle) {
        combine(lifecycle.currentStateFlow, player.isPlaying) { app, playing ->
            playing && !app.isAtLeast(Lifecycle.State.STARTED)
        }.collect { unseen -> if (unseen) state.pausePlayback(player, api, scope) }
    }
}
