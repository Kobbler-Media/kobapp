package dev.kobbler.app.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine

/** Whether any of the app is on screen; fed from the root composable's lifecycle. */
object AppForeground {
    private val inFront = MutableStateFlow(true)
    val state: StateFlow<Boolean> = inFront

    private val walkedAway = MutableStateFlow(false)

    /** Off screen because the viewer went elsewhere or turned the screen off. A screensaver hides the app without this. */
    val left: Flow<Boolean> = combine(inFront, walkedAway) { front, away -> away && !front }

    fun set(value: Boolean) {
        inFront.value = value
    }

    fun setWalkedAway(value: Boolean) {
        walkedAway.value = value
    }
}
