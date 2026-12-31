package dev.kobbler.app.data

import androidx.compose.runtime.Immutable
import io.ktor.http.encodeURLParameter
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A whole list behind a row on Home. The server can't sort Trending or narrow it to a service. */
enum class TitleList(val title: String, val param: String, val sorts: List<TitleSort>, val byService: Boolean = true) {
    New("New releases", "new", TitleSort.entries),
    Popular("Popular", "popular", listOf(TitleSort.Popular, TitleSort.Newest, TitleSort.Rating)),
    Trending("Trending", "trending", emptyList(), byService = false),
}

enum class TitleKind(val label: String, val param: String?) {
    All("All", null),
    Movies("Movies", "movie"),
    Shows("TV", "tv"),
}

enum class TitleSort(val label: String, val param: String) {
    Newest("Newest", "newest"),
    Popular("Most popular", "popular"),
    Rating("Highest rated", "rating"),
}

enum class ReleasePeriod(val label: String, val days: Int) {
    // Further back than film goes.
    All("All time", 55_000),
    Month("Past month", 30),
    Quarter("Past 3 months", 90),
    Year("Past year", 365),
}

@Immutable
@Serializable
data class StreamingServiceChoice(val id: Int, val name: String)

/** What the server can narrow a list by. */
@Immutable
@Serializable
data class TitleChoices(
    val genres: List<String> = emptyList(),
    val services: List<StreamingServiceChoice> = emptyList(),
)

@Immutable
data class TitleFilter(
    val list: TitleList = TitleList.New,
    val kind: TitleKind = TitleKind.All,
    val sort: TitleSort? = list.sorts.firstOrNull(),
    val period: ReleasePeriod = ReleasePeriod.All,
    val minVotes: Int = if (list == TitleList.New) 10 else 0,
    val minScore: Int? = null,
    val genre: String? = null,
    val serviceId: Int? = null,
) {
    // Any date and any votes are what Popular and Trending are without being asked. Asking for all time
    // would leave out what is still to come.
    private val saysAll get() = list == TitleList.New

    fun query(cursor: String?): String = listOfNotNull(
        kind.param?.let { "type=$it" },
        sort?.let { "sort=${it.param}" },
        "days=${period.days}".takeIf { saysAll || period != ReleasePeriod.All },
        "min_votes=$minVotes".takeIf { saysAll || minVotes > 0 },
        minScore?.let { "min_score=$it" },
        genre?.let { "genre=${it.encodeURLParameter()}" },
        serviceId?.let { "service=$it" },
        cursor?.let { "cursor=$it" },
    ).joinToString("&")
}

@Serializable
data class SeeAllDto(val list: String, val type: String? = null, val service: Int? = null) {
    fun toFilter(): TitleFilter? = TitleList.entries.find { it.param == list }?.let { found ->
        TitleFilter(found, TitleKind.entries.first { it.param == type }, serviceId = service)
    }
}

@Serializable
data class DiscoverListDto(
    val items: List<DiscoverItemDto> = emptyList(),
    @SerialName("next_cursor") val nextCursor: String? = null,
)

class DiscoverListPage(val items: List<DiscoverItem>, val next: String?)
