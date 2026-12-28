package dev.kobbler.app.data

import androidx.compose.runtime.Immutable
import io.ktor.http.encodeURLParameter
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

const val NewReleasesSection = "new_releases"

enum class ReleaseKind(val label: String, val param: String?) {
    All("All", null),
    Movies("Movies", "movie"),
    Shows("TV", "tv"),
}

enum class ReleaseSort(val label: String, val param: String) {
    Newest("Newest", "newest"),
    Popular("Most popular", "popular"),
    Rating("Highest rated", "rating"),
}

enum class ReleasePeriod(val label: String, val days: Int) {
    Month("Past month", 30),
    Quarter("Past 3 months", 90),
    Year("Past year", 365),
    // Further back than film goes; a server that caps it at a year still answers.
    All("All time", 55_000),
}

@Immutable
@Serializable
data class StreamingServiceChoice(val id: Int, val name: String)

/** What the server can narrow New Releases by. */
@Immutable
@Serializable
data class ReleaseChoices(
    val genres: List<String> = emptyList(),
    val services: List<StreamingServiceChoice> = emptyList(),
)

@Immutable
data class ReleaseFilter(
    val kind: ReleaseKind = ReleaseKind.All,
    val sort: ReleaseSort = ReleaseSort.Newest,
    val period: ReleasePeriod = ReleasePeriod.Quarter,
    val minVotes: Int = DefaultMinVotes,
    val minScore: Int? = null,
    val genre: String? = null,
    val service: StreamingServiceChoice? = null,
) {
    fun query(cursor: String?): String = listOfNotNull(
        kind.param?.let { "type=$it" },
        "sort=${sort.param}",
        "days=${period.days}",
        "min_votes=$minVotes",
        minScore?.let { "min_score=$it" },
        genre?.let { "genre=${it.encodeURLParameter()}" },
        service?.let { "service=${it.id}" },
        cursor?.let { "cursor=$it" },
    ).joinToString("&")

    companion object {
        const val DefaultMinVotes = 10
    }
}

@Serializable
data class NewReleasesDto(
    val items: List<DiscoverItemDto> = emptyList(),
    @SerialName("next_cursor") val nextCursor: String? = null,
)

class NewReleasesPage(val items: List<DiscoverItem>, val next: String?)
