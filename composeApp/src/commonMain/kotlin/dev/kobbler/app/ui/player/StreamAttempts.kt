package dev.kobbler.app.ui.player

import dev.kobbler.app.data.StreamOption
import dev.kobbler.app.ui.detail.sameCopyAs
import dev.kobbler.kobplayer.Player
import dev.kobbler.app.data.KobblerApi
import kotlinx.coroutines.CoroutineScope

/** Which stream is being started, and the ones given up on before they showed anything: Play does not go back to those by itself. */
internal class StreamAttempts {
    private class Attempt(val option: StreamOption, val picked: Boolean)

    private var current: Attempt? = null
    private val dead = mutableListOf<StreamOption>()

    fun trying(option: StreamOption, picked: Boolean) {
        if (current?.option?.sameCopyAs(option) != true) leave()
        current = Attempt(option, picked)
    }

    fun played() {
        current?.let { played -> dead.removeAll { it.sameCopyAs(played.option) } }
        current = null
    }

    fun giveUp() {
        current?.let { dead += it.option }
        current = null
    }

    /** Left without a word: only a stream the viewer picked is taken to be at fault. */
    fun leave() {
        if (current?.picked == true) giveUp()
        current = null
    }

    fun isDead(option: StreamOption): Boolean = dead.any { it.sameCopyAs(option) }

    fun alive(options: List<StreamOption>): List<StreamOption> = options.filterNot(::isDead).ifEmpty { options }
}

/** Offers the list of streams from the first moment of a start; a library file has none to offer. */
internal val GlobalPlayerState.canChooseStream: Boolean
    get() = onChooseRelease != null || (isDebrid && onSwitchStream != null)

/** Ends a start that has shown nothing yet and opens the list of streams. */
internal fun GlobalPlayerState.chooseAnotherStream(player: Player?, api: KobblerApi?, scope: CoroutineScope) {
    val choose = onChooseRelease ?: onSwitchStream ?: return
    attempts.giveUp()
    if (player != null && api != null) cancelStart(player, api, scope) else onPreparingCancel?.invoke() ?: cancelPreparing()
    choose()
}

/** A shell raised before its page was up gets a way out and a way to another stream from the page that fills it. */
internal fun GlobalPlayerState.takeOverShell(choose: () -> Unit, cancelStart: () -> Unit) {
    if (!isPreparing || mediaId != null) return
    onChooseRelease = choose
    onPreparingCancel = {
        cancelStart()
        cancelPreparing()
    }
}

/** Takes down a shell nothing was loaded for, unless it now follows a download or an error. */
internal fun GlobalPlayerState.lowerIdleShell() {
    if (mediaId == null && loadingError == null && cachingProgress == null) cancelPreparing()
}
