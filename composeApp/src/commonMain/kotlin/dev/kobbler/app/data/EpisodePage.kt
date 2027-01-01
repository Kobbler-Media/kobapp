package dev.kobbler.app.data

import androidx.compose.runtime.Immutable
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class RatedKind { Movie, Show, Episode, Book }

@Serializable
internal data class MyRatingDto(val rating: Double? = null)

@Serializable
internal data class EpisodeCreditsDto(
    @SerialName("series_regulars") val regulars: List<EpisodeCreditDto> = emptyList(),
    @SerialName("guest_stars") val guests: List<EpisodeCreditDto> = emptyList(),
    val crew: List<EpisodeCreditDto> = emptyList(),
)

@Serializable
internal data class EpisodeCreditDto(
    @SerialName("person_id") val personId: String? = null,
    val name: String,
    val character: String? = null,
    val department: String? = null,
    val job: String? = null,
    @SerialName("image_url") val imageUrl: String? = null,
)

@Immutable
data class EpisodePage(
    val show: TvShow,
    val seasonIdx: Int,
    val episodeIdx: Int,
    val rating: Float? = null,
    val cast: List<CastMember> = emptyList(),
    val directors: List<String> = emptyList(),
    val writers: List<String> = emptyList(),
) {
    val season: Season get() = show.seasons[seasonIdx]
    val episode: Episode get() = season.episodes[episodeIdx]

    /** The episode [step] places along, across seasons. */
    fun neighbour(step: Int): Pair<Season, Episode>? {
        val order = show.runFrom(seasonIdx)
        return order.getOrNull(order.indexOfFirst { it.third.id == episode.id } + step)?.let { (s, _, episode) -> show.seasons[s] to episode }
    }
}
