package dev.kobbler.app.data

import kotlinx.serialization.SerializationException

/**
 * What a search source that failed tells the viewer. Only a 4xx carries text meant for
 * them; a 5xx body names hosts and engine internals, so that gets [unanswered] instead.
 */
internal fun searchFailure(e: Exception, unanswered: String): String = when (e) {
    is ApiException -> e.serverMessage?.takeIf { e.statusCode in 400..499 } ?: unanswered
    is SerializationException -> unanswered
    else -> "Couldn't reach the server."
}

internal fun providerLabel(provider: String?): String = when (provider?.lowercase()) {
    null -> "The search provider"
    "tmdb" -> "TMDB"
    "tvdb" -> "TVDB"
    "hardcover" -> "Hardcover"
    "googlebooks", "google_books" -> "Google Books"
    "openlibrary", "open_library" -> "Open Library"
    "thesportsdb" -> "TheSportsDB"
    "audible" -> "Audible"
    else -> provider
}
