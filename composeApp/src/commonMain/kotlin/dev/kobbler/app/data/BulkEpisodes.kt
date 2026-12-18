package dev.kobbler.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class BulkEpisodeAction(internal val wire: String) {
    Unwant("unwant"),
    MarkWatched("mark_watched"),
    MarkUnwatched("mark_unwatched"),
}

@Serializable
data class BulkEpisodeResult(
    @SerialName("episodes_affected") val episodesAffected: Int = 0,
    @SerialName("auto_want_disabled") val autoWantDisabled: Boolean = false,
)
