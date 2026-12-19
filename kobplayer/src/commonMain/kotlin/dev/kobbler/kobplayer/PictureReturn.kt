package dev.kobbler.kobplayer

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

// A title that never draws again must still let go of the held frame.
internal const val PictureReturnTimeoutMs = 3_000L

/**
 * Decides when the frame held over a lost surface gives way to the player's own picture.
 *
 * A title paused on return keeps it until it plays or is sought: the held frame is the picture
 * it is paused on, and neither engine can be relied on to draw that one again.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class PictureReturn(private val scope: CoroutineScope, private val state: StateFlow<PlayerState>) {
    private val _returns = MutableStateFlow(0)
    val returns: StateFlow<Int> = _returns.asStateFlow()

    private val drawn = MutableStateFlow(false)
    private val standsIn = MutableStateFlow(false)
    private var surfaceAway = false
    private var waiting: Job? = null

    private val held get() = standsIn.value && state.value == PlayerState.PAUSED

    fun surfaceLost() {
        surfaceAway = true
        waiting?.cancel()
    }

    fun surfaceBack() {
        surfaceAway = false
        await(paused = state.value == PlayerState.PAUSED)
    }

    /** Another open's first picture is what lifts the frame. */
    fun opening() {
        if (!surfaceAway) await(paused = false)
    }

    fun nothingToDraw() {
        surfaceAway = false
        waiting?.cancel()
        _returns.update { it + 1 }
    }

    fun pictureDrawn() {
        drawn.value = true
    }

    /** Evidence of a picture only while one is due: a paused title's clock reports without drawing. */
    fun clockReported() {
        if (!held) drawn.value = true
    }

    fun sought() {
        if (!held) return
        drawn.value = false
        standsIn.value = false
    }

    private fun await(paused: Boolean) {
        waiting?.cancel()
        drawn.value = false
        standsIn.value = paused
        waiting = scope.launch {
            combine(state, standsIn) { now, standing -> standing && now == PlayerState.PAUSED }
                .distinctUntilChanged()
                .transformLatest { holding ->
                    if (holding) return@transformLatest
                    withTimeoutOrNull(PictureReturnTimeoutMs) { drawn.first { it } }
                    emit(Unit)
                }
                .first()
            _returns.update { it + 1 }
        }
    }
}
