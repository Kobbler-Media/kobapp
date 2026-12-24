package dev.kobbler.app.ui.player

import kotlinx.coroutines.withTimeoutOrNull

/** What a player does when the app under it is going. */
internal interface Departure {
    suspend fun leave()

    /** For a web page, which can still send as it closes but gets no time to wait: [delete] is handed each session's URL. */
    fun abandon(delete: (url: String, authorization: String) -> Unit)
}

/**
 * The last word before the process goes. Quitting the desktop app tears the composition
 * down with the JVM right behind it, so nothing launched from a disposal gets to finish.
 */
object PlaybackExit {
    private var departure: Departure? = null

    internal fun register(departure: Departure) {
        this.departure = departure
    }

    internal fun unregister(departure: Departure) {
        if (this.departure === departure) this.departure = null
    }

    suspend fun flush() {
        withTimeoutOrNull(FLUSH_TIMEOUT_MS) { runCatching { departure?.leave() } }
    }

    fun abandon(delete: (url: String, authorization: String) -> Unit) {
        departure?.abandon(delete)
    }

    private const val FLUSH_TIMEOUT_MS = 2_000L
}
