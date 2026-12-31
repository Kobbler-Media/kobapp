package dev.kobbler.app.ui.player

import dev.kobbler.kobplayer.Player

/**
 * Raises the loading shell over a title already open, which stays paused underneath and comes back if
 * the switch is called off. Not stopped: its playhead is where the new release picks up.
 * Returns what calls the switch off.
 */
internal fun GlobalPlayerState.beginSwitching(player: Player, streamed: StreamedTitle, abandon: () -> Unit): () -> Unit {
    val wasPlaying = player.isPlaying.value
    val wasFullscreen = isFullscreen
    val wasPaused = viewerPause.setAside()
    val restoreTitle = if (streamed.id == mediaId) ({}) else nameAs(streamed)
    player.pause()
    val cancel = {
        abandon()
        onPreparingCancel = null
        onChooseRelease = null
        preparingNote = null
        isPreparing = false
        isFullscreen = wasFullscreen
        restoreTitle()
        viewerPause.restore(wasPaused)
        if (wasPlaying) player.play()
    }
    preparingNote = null
    loadingError = null
    onPreparingCancel = cancel
    isPreparing = true
    isFullscreen = true
    return cancel
}

private fun GlobalPlayerState.nameAs(streamed: StreamedTitle): () -> Unit {
    val (oldTitle, oldSubtitle, oldPoster) = Triple(title, subtitle, posterUrl)
    val (oldLogo, oldBackdrop) = logoUrl to backdropUrl
    title = streamed.title
    subtitle = streamed.subtitle
    posterUrl = streamed.posterUrl
    logoUrl = streamed.logoUrl
    backdropUrl = streamed.backdropUrl
    return {
        title = oldTitle
        subtitle = oldSubtitle
        posterUrl = oldPoster
        logoUrl = oldLogo
        backdropUrl = oldBackdrop
    }
}
