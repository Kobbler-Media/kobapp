package dev.kobbler.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A title from Discover that now has a place in the library, with the episodes of the seasons asked for. */
@Serializable
data class AddedTitle(@SerialName("media_id") val mediaId: String, val seasons: List<AddedSeason> = emptyList()) {
    fun season(number: Int): AddedSeason = seasons.firstOrNull { it.number == number } ?: throw Exception("Season $number is no longer listed")

    fun episodeId(ref: DiscoverEpisodeRef): String =
        season(ref.season).episodes.firstOrNull { it.number == ref.episode }?.id ?: throw Exception("The episode is no longer listed")
}

@Serializable
data class AddedSeason(
    @SerialName("season_id") val id: String,
    @SerialName("season_number") val number: Int,
    val episodes: List<AddedEpisode> = emptyList(),
)

@Serializable
data class AddedEpisode(@SerialName("episode_id") val id: String, @SerialName("episode_number") val number: Int)
