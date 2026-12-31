package dev.kobbler.app.data

import androidx.compose.runtime.Immutable
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Immutable
@Serializable
data class Trailer(@SerialName("youtube_id") val youtubeId: String, val name: String) {
    val url get() = "https://www.youtube.com/watch?v=$youtubeId"
}

@Immutable
@Serializable
data class TitleScores(
    val imdb: Float? = null,
    @SerialName("rotten_tomatoes") val rottenTomatoes: Int? = null,
)

@Immutable
data class TitleRow(val title: String, val items: List<DiscoverItem>)

@Immutable
data class TitleExtras(
    /** The film's series, then what is only like it. */
    val rows: List<TitleRow> = emptyList(),
    val trailer: Trailer? = null,
    val scores: TitleScores? = null,
)

@Serializable
data class TitleExtrasDto(
    val related: List<DiscoverItemDto> = emptyList(),
    val collection: CollectionDto? = null,
    val trailer: Trailer? = null,
    val scores: TitleScores? = null,
) {
    @Serializable
    data class CollectionDto(val name: String, val items: List<DiscoverItemDto> = emptyList())

    fun toModel(base: String): TitleExtras {
        fun row(title: String, items: List<DiscoverItemDto>) = TitleRow(title, items.map { it.toDiscoverItem(base) })
        return TitleExtras(
            rows = listOfNotNull(collection?.let { row(it.name, it.items) }, row("More like this", related)).filter { it.items.isNotEmpty() },
            trailer = trailer,
            scores = scores,
        )
    }
}

@Immutable
data class PersonPage(val person: Person, val credits: List<FilmographyCredit>, val libraryId: String? = null)

@Serializable
data class DiscoverPersonDto(
    val name: String,
    @SerialName("library_id") val libraryId: String? = null,
    @SerialName("image_url") val imageUrl: String? = null,
    val bio: String? = null,
    @SerialName("birth_date") val birthDate: String? = null,
    @SerialName("death_date") val deathDate: String? = null,
    @SerialName("place_of_birth") val placeOfBirth: String? = null,
    @SerialName("known_for_department") val knownForDepartment: String? = null,
    val credits: List<FilmographyCreditDto> = emptyList(),
)
