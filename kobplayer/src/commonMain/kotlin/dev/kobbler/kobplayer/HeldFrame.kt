package dev.kobbler.kobplayer

/**
 * The picture copied as the app is left, to stand in for a surface lost while it is away.
 *
 * A copy is only good for the absence it was taken for: one the surface outlived would stand
 * in at the next loss, showing a frame from long before.
 */
internal class HeldFrame<T : Any> {
    private var copy: T? = null

    var shown: T? = null
        private set

    // The surface under a frame still standing in may be blank.
    fun copied(frame: T?) {
        if (shown == null) copy = frame
    }

    fun surfaceLost(): T? {
        shown = copy
        return shown
    }

    fun appReturned() {
        if (shown == null) copy = null
    }

    fun released() {
        shown = null
        copy = null
    }
}
