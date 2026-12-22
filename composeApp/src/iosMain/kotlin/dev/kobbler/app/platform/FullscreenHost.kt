package dev.kobbler.app.platform

/** The Swift app's side of [PlaybackLifecycle.setFullscreenMode]: only its app delegate can restrict orientation. */
object FullscreenHost {
    var onChange: ((Boolean) -> Unit)? = null
}
