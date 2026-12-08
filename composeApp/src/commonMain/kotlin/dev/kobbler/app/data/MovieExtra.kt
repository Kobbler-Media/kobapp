package dev.kobbler.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A title on a movie's disc besides the film: a featurette, deleted scene or trailer. */
@Serializable
data class MovieExtra(
    @SerialName("file_id") val fileId: String,
    @SerialName("disc_playlist") val discPlaylist: Int,
    val kind: String,
    val name: String? = null,
    @SerialName("duration_seconds") val durationSeconds: Double,
)
