package dev.kobbler.app.ui.player

import dev.kobbler.kobplayer.Player

/**
 * Raises the loading shell over a title already open, which stays paused underneath and comes back if
 * the switch is called off. Not stopped: its playhead is where the new release picks up.
 * Returns what calls the switch off.
 */
internal fun GlobalPlayerState.beginSwitching(player: Player, release: PickedRelease, abandon: () -> Unit): () -> Unit {
    val wasPlaying = player.isPlaying.value
    val wasFullscreen = isFullscreen
    val wasPaused = viewerPause.setAside()
    val restoreTitle = if (release.id == mediaId) ({}) else nameAs(release)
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

private fun GlobalPlayerState.nameAs(release: PickedRelease): () -> Unit {
    val (oldTitle, oldSubtitle, oldPoster) = Triple(title, subtitle, posterUrl)
    val (oldLogo, oldBackdrop) = logoUrl to backdropUrl
    title = release.title
    subtitle = release.subtitle
    posterUrl = release.posterUrl
    logoUrl = null
    backdropUrl = null
    return {
        title = oldTitle
        subtitle = oldSubtitle
        posterUrl = oldPoster
        logoUrl = oldLogo
        backdropUrl = oldBackdrop
    }
}
