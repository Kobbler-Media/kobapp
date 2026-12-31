package dev.kobbler.app.ui.player

import dev.kobbler.kobplayer.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** What a stream is played as while it is found and resolved: the player opens on it at once. */
class StreamedTitle(
    val id: String,
    val title: String,
    val subtitle: String?,
    val posterUrl: String?,
    val backdropUrl: String? = null,
    val logoUrl: String? = null,
)

/**
 * Raises the player on [streamed] and runs [play], which finds a stream and opens it. A title already open
 * waits underneath, and comes back if the start is called off or comes to nothing.
 */
internal fun GlobalPlayerState.startStream(
    scope: CoroutineScope,
    player: Player?,
    streamed: StreamedTitle,
    choose: () -> Unit,
    note: String? = null,
    onCalledOff: () -> Unit = {},
    play: suspend () -> Unit,
) {
    var playing: Job? = null
    val callOff = if (mediaId != null && player != null) {
        val giveBack = beginSwitching(player, streamed) { playing?.cancel() }
        onChooseRelease = choose
        preparingNote = note
        {
            giveBack()
            onCalledOff()
        }.also { onPreparingCancel = it }
    } else {
        beginPreparing(
            id = streamed.id,
            newTitle = streamed.title,
            newSubtitle = streamed.subtitle,
            newPosterUrl = streamed.posterUrl,
            newBackdropUrl = streamed.backdropUrl,
            newLogoUrl = streamed.logoUrl,
            note = note,
            onCancel = {
                playing?.cancel()
                cancelPreparing()
            },
            onChooseRelease = choose,
        )
        null
    }
    playing = scope.launch {
        play()
        lowerIdleShell()
        if (callOff != null && onPreparingCancel === callOff) {
            if (isPreparing) callOff() else onPreparingCancel = null
        }
    }
}
